package app.hushgram.extension.instagram.download;

import android.content.Context;
import android.widget.Toast;
import app.hushgram.extension.shared.Utils;
import app.hushgram.extension.shared.settings.HushgramPause;
import java.lang.ref.WeakReference;
import java.io.File;
import java.util.UUID;
import java.util.concurrent.*;
import app.hushgram.extension.instagram.direct.ChatAccounts;
import app.hushgram.extension.instagram.settings.SavedInstants;

public final class InstantPhoto {
    private static WeakReference<Object> active = new WeakReference<>(null);
    private static int key = 0x53470000;
    private InstantPhoto() {}

    public static synchronized int bind(Object photo, Integer mode) {
        if (photo == null || !Utils.settingsReady() || HushgramPause.isPaused()) {
            active.clear();
            return 0;
        }
        if (active.get() != photo) {
            active = new WeakReference<>(photo);
            key = key == 0x5347ffff ? 0x53470001 : key + 1;
        }
        return key;
    }

    public static synchronized int current() { return key; }

    private static String username(Object photo) {
        try {
            Object user = photo.getClass().getField("A09").get(photo);
            Object info = user.getClass().getField("A08").get(user);
            String name = (String)info.getClass().getField("A7R").get(info);
            if (name != null && name.matches("[a-zA-Z0-9._]{1,30}")) return name;
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        return "";
    }

    private static final ExecutorService io = new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(48),new ThreadPoolExecutor.AbortPolicy());
    private static String requested;
    private static long requestTime;

    private static String identity(Object photo,String account) throws ReflectiveOperationException {
        String id=(String)photo.getClass().getField("A0G").get(photo);
        if(id==null || id.isEmpty())return null;
        return UUID.nameUUIDFromBytes((account+"/"+id).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    }

    private static void notice(Context c,String text) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> Toast.makeText(c,text,Toast.LENGTH_SHORT).show());
    }

    public static synchronized void select(int id) {
        if(id!=key || HushgramPause.isPaused())return;
        Context c=Utils.getContext();
        if(c==null)return;
        try {
            Object photo=active.get();
            String account=ChatAccounts.active();
            if(photo!=null && account!=null) {
                requested=identity(photo,account);
                if(requested!=null) {
                    requestTime=android.os.SystemClock.elapsedRealtime();
                    notice(c,"Advance past this photo to download it");
                    return;
                }
            }
        } catch(ReflectiveOperationException | RuntimeException ignored) {}
        notice(c,"Could not identify the current Instant");
    }

    public static void finished(Object photo,Long duration) {
        try {
            if(photo==null || duration==null || duration<=0 || !Utils.settingsReady() || HushgramPause.isPaused())return;
            String account=ChatAccounts.active();
            Context c=Utils.getContext();
            if(account==null || c==null)return;
            String id=identity(photo,account);
            if(id==null)return;
            boolean manual;
            synchronized(InstantPhoto.class) {
                manual=id.equals(requested) && android.os.SystemClock.elapsedRealtime()-requestTime<300000;
                if(manual)requested=null;
            }
            if(!manual && !SavedInstants.enabled(c,account))return;
            long time=System.currentTimeMillis();
            try {
                io.execute(()->archive(c,photo,account,id,time,manual));
            } catch(RejectedExecutionException full) { notice(c,"Instant queue full. This photo was skipped."); }
        } catch(ReflectiveOperationException | RuntimeException ignored) {}
    }

    private static void archive(Context c,Object photo,String account,String id,long time,boolean manual) {
        File tmp=null;
        try {
            if(!account.equals(ChatAccounts.active()) || HushgramPause.isPaused() || (!manual && !SavedInstants.enabled(c,account)))return;
            File dest=SavedInstants.local(c,account,id);
            android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds=true;
            if(!dest.isFile()) {
                Object image=photo.getClass().getMethod("A00").invoke(photo);
                if(image==null)throw new java.io.IOException();
                String url=(String)image.getClass().getMethod("getUrl").invoke(image);
                if(url==null || !url.startsWith("https://"))throw new java.io.IOException();
                File dir=dest.getParentFile();
                if(!dir.isDirectory() && !dir.mkdirs())throw new java.io.IOException();
                tmp=File.createTempFile("instant",".part",dir);
                Downloader.Result result=Downloader.fetch(url,Downloader.Kind.IMAGE,tmp,MediaSave.policyFor(c),16L<<20,Downloader.SILENT);
                if(!result.ok())throw new java.io.IOException();
                android.graphics.BitmapFactory.decodeFile(tmp.getPath(),bounds);
                if(bounds.outWidth<=0 || bounds.outHeight<=0 || bounds.outMimeType==null)throw new java.io.IOException();
                if(!account.equals(ChatAccounts.active()) || HushgramPause.isPaused() || (!manual && !SavedInstants.enabled(c,account)))return;
                if(!tmp.renameTo(dest))throw new java.io.IOException();
            } else android.graphics.BitmapFactory.decodeFile(dest.getPath(),bounds);
            SavedInstants.index(c,account,id,username(photo),time);
            if(manual)export(c,account,id,bounds.outMimeType);
        } catch(Exception e) {
            if(manual)notice(c,"Unable to save this photo");
            else SavedInstants.failed(c,account);
        } finally { if(tmp!=null)tmp.delete(); }
    }

    public static void export(Context c,String account,String id,String mime) {
        if(!account.equals(ChatAccounts.active()) || HushgramPause.isPaused())return;
        File file=SavedInstants.local(c,account,id);
        Context app=c.getApplicationContext();
        if(!file.isFile() || mime==null || !mime.startsWith("image/") ||
                MediaSave.startPicture(app,PostDetails.NONE,(writer,progress)->Downloader.publish(file,mime,writer,progress))==null)
            notice(app,"Unable to start download");
    }
}
