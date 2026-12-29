package app.hushgram.extension.instagram.settings;

import android.app.*;
import android.content.*;
import android.net.Uri;
import java.io.File;
import android.graphics.BitmapFactory;
import app.hushgram.extension.instagram.download.InstantPhoto;
import android.widget.*;
import java.util.*;
import java.text.DateFormat;
import org.json.JSONArray;
import app.hushgram.extension.instagram.direct.ChatAccounts;

public final class SavedInstants {
    private static final java.util.concurrent.ExecutorService images=java.util.concurrent.Executors.newSingleThreadExecutor();
    public static boolean enabled(Context c,String account) {
        return c.getSharedPreferences(KEY,0).getBoolean("auto:"+account,false);
    }
    public static File local(Context c,String account,String id) {
        if(!account.matches("[0-9]{1,30}") || !id.matches("[a-f0-9-]{36}"))throw new IllegalArgumentException();
        return new File(new File(c.getNoBackupFilesDir(),"viewed-"+account),id);
    }
    public static void failed(Context c,String account) {
        c.getSharedPreferences(KEY,0).edit().putLong("failed:"+account,System.currentTimeMillis()).apply();
    }
    public static void index(Context c,String account,String id,String owner,long time) {
        SharedPreferences db=c.getSharedPreferences(KEY,0);
        JSONArray row=new JSONArray().put(owner).put(time).put("local:"+id).put(false);
        db.edit().putString(account+"/local:"+id,row.toString()).apply();
        ArrayList<JSONArray> localRows=new ArrayList<>();
        for(Map.Entry<String,?> e:db.getAll().entrySet()) {
            if(!e.getKey().startsWith(account+"/local:"))continue;
            try { localRows.add(new JSONArray((String)e.getValue())); }catch(Exception ignored){}
        }
        localRows.sort((x,y)->Long.compare(y.optLong(1),x.optLong(1)));
        long total=0;
        SharedPreferences.Editor edit=db.edit();
        for(JSONArray entry:localRows) {
            File f=local(c,account,entry.optString(2).substring(6));
            total+=f.length();
            if(total>(512L<<20) || time-entry.optLong(1)>365L*86400000L || !f.exists()) {
                if(!f.exists() || f.delete())edit.remove(account+"/"+entry.optString(2));
            }
        }
        edit.apply();
    }
    private static void preview(Activity a,String account,String id,String label, Runnable refresh) {
        File file=local(a,account,id);
        images.execute(()->{
            BitmapFactory.Options o=new BitmapFactory.Options();
            o.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(file.getPath(),o);
            o.inSampleSize=1;
            while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1600)o.inSampleSize*=2;
            o.inJustDecodeBounds=false;
            android.graphics.Bitmap bitmap=BitmapFactory.decodeFile(file.getPath(),o);
            a.runOnUiThread(()->{
                if(a.isFinishing() || a.isDestroyed() || !account.equals(ChatAccounts.active()))return;
                ImageView image=new ImageView(a);
                image.setAdjustViewBounds(true);
                image.setMaxHeight(a.getResources().getDisplayMetrics().heightPixels/2);
                image.setImageBitmap(bitmap);
                ShaiSheet sheet=new ShaiSheet(a).heading(label).setNegativeButton("Close",null);
                if(bitmap!=null)sheet.setView(image).setPositiveButton("Download",(d,w)->InstantPhoto.export(a,account,id,o.outMimeType));
                else sheet.setMessage("This photo is unavailable.");
                sheet.setNeutralButton("Remove photo",(d,w)->{
                    if(!account.equals(ChatAccounts.active()))return;
                    if(file.exists() && !file.delete()){toast(a,"Could not remove photo");return;}
                    a.getSharedPreferences(KEY,0).edit().remove(account+"/local:"+id).apply();
                    refresh.run();
                });
                sheet.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
                sheet.show();
            });
        });
    }
    static final int PICK = 23461;
    private static final String KEY="saved_instants_v1";
    static boolean within(long when,long now,int days) {
        return when>0 && when<=now && now-when<=days*86400000L;
    }
    static void toast(Activity a,String s) { Toast.makeText(a,s,Toast.LENGTH_SHORT).show(); }
    static void open(HushgramPreferenceFragment page,int days) {
        Activity a=page.getActivity();
        if(a==null || a.isFinishing())return;
        String account=ChatAccounts.active();
        if(account==null || account.isEmpty()){toast(a,"Open Instagram with an active account first.");return;}
        SharedPreferences db=a.getSharedPreferences(KEY,0);
        long now=System.currentTimeMillis();
        ArrayList<JSONArray> rows=new ArrayList<>();
        for(Map.Entry<String,?> e:db.getAll().entrySet()){
            if(!e.getKey().startsWith(account+"/"))continue;
            try{
                JSONArray row=new JSONArray((String)e.getValue());
                if(within(row.getLong(1),now,days))rows.add(row);
            }catch(Exception ignored){}
        }
        rows.sort((x,y)->Long.compare(y.optLong(1),x.optLong(1)));
        LinearLayout box=new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        boolean on=enabled(a,account);
        TextView toggle=ShaiSheet.label(a,on?"Photo history  ·  On":"Photo history  ·  Off",16,ScreenColors.current().heading);
        toggle.setPadding(0,0,0,ShaiSheet.dp(box,8));
        toggle.setMinHeight(ShaiSheet.dp(box,48));
        toggle.setGravity(android.view.Gravity.CENTER_VERTICAL);
        box.addView(toggle);
        if(db.getLong("failed:"+account,0)>0) {
            box.addView(ShaiSheet.label(a,"Some photos could not be saved. "+DateFormat.getDateTimeInstance().format(new Date(db.getLong("failed:"+account,0))),13,ScreenColors.current().summary));
        }
        LinearLayout filters=new LinearLayout(a);
        ScreenColors colors=ScreenColors.current();
        int pad=ShaiSheet.dp(box,12);
        filters.setPadding(6,6,6,6);
        filters.setBackground(ShaiSheet.round(box,colors.iconSurface,13));
        box.addView(filters);
        ListView list=new ListView(a);
        ArrayList<String> labels=new ArrayList<>();
        for(JSONArray r:rows)labels.add((r.optString(0).isEmpty()?"Instant":"@"+r.optString(0))+"   ·   "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(r.optLong(1))));
        if(rows.isEmpty())labels.add("No photos in this range");
        list.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_list_item_1,labels){
            public android.view.View getView(int i, android.view.View old, android.view.ViewGroup parent){
                TextView t=ShaiSheet.label(a,getItem(i),16,rows.isEmpty()?colors.summary:colors.title);
                t.setPadding(0,pad,0,pad);
                t.setMinHeight(rows.isEmpty()?pad*10:pad*5);
                if(rows.isEmpty())t.setGravity(android.view.Gravity.CENTER);
                return t;
            }
            public boolean isEnabled(int i){return !rows.isEmpty();}
        });
        list.setDivider(new android.graphics.drawable.ColorDrawable(colors.outline));
        list.setDividerHeight(1);
        box.addView(list,new LinearLayout.LayoutParams(-1,-2,1f));
        ShaiSheet dialog=new ShaiSheet(a).heading("Viewed Instants").setView(box)
            .setNegativeButton("Close",null).setPositiveButton("Add file",(d,w)->{
                if(!account.equals(ChatAccounts.active()))return;
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"})
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try{page.startActivityForResult(pick,PICK);}catch(RuntimeException ex){toast(a,"File picker unavailable");}
            });
        toggle.setOnClickListener(v->{
            if(!account.equals(ChatAccounts.active()))return;
            new ShaiSheet(a).heading(on?"Pause photo history?":"Enable photo history?")
                .setMessage(on?"Your existing photos stay here.":"After you advance, SHAIGRAM downloads each viewed photo into private storage using mobile data or Wi-Fi. Only keep photos you have permission to save. Oldest photos are removed on new saves after 365 days or 512 MB.")
                .setNegativeButton("Cancel",null).setPositiveButton(on?"Pause":"Enable",(d,w)->{
                    if(!account.equals(ChatAccounts.active()))return;
                    db.edit().putBoolean("auto:"+account,!on).remove("failed:"+account).apply();
                    dialog.dismiss();open(page,days);
                }).show();
        });
        for(int n:new int[]{7,30,365}){
            TextView b=ShaiSheet.label(a,"",15,colors.title);
            b.setGravity(android.view.Gravity.CENTER);
            b.setSelected(days==n);
            b.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
            b.setBackground(ShaiSheet.round(b,days==n?colors.rows:0,11));
            b.setText(n+"d");
            b.setEnabled(days!=n);
            b.setOnClickListener(v->{dialog.dismiss();open(page,n);});
            filters.addView(b,new LinearLayout.LayoutParams(0,pad*4,1));
        }
        list.setOnItemClickListener((parent,v,i,id)->{
            if(rows.isEmpty() || !account.equals(ChatAccounts.active()))return;
            JSONArray row=rows.get(i);
            if(row.optString(2).startsWith("local:")) {
                preview(a,account,row.optString(2).substring(6),labels.get(i),()->{dialog.dismiss();open(page,days);});
                return;
            }
            Uri uri=Uri.parse(row.optString(2));
            new ShaiSheet(a).heading(labels.get(i)).setPositiveButton("View",(d,w)->{
                if(!account.equals(ChatAccounts.active()))return;
                try{
                    String type=a.getContentResolver().getType(uri);
                    if(type==null || !(type.startsWith("image/") || type.startsWith("video/")))throw new IllegalArgumentException();
                    a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                }catch(RuntimeException ex){toast(a,"File or viewer unavailable. Select the file again.");}
            }).setNeutralButton("Remove link",(d,w)->{
                db.edit().remove(account+"/"+uri).apply();
                boolean shared=false;
                for(String key:db.getAll().keySet())if(key.endsWith("/"+uri))shared=true;
                if(!shared && row.optBoolean(3,true))try{a.getContentResolver().releasePersistableUriPermission(uri,1);}catch(RuntimeException ignored){}
                dialog.dismiss();open(page,days);
            }).setNegativeButton("Close",null).show();
        });
        dialog.show();
    }
    static void add(HushgramPreferenceFragment page,Intent data){
        Activity a=page.getActivity();
        Uri u=data.getData();
        String account=ChatAccounts.active();
        if(a==null || u==null || !"content".equals(u.getScheme()) || account==null || account.isEmpty())return;
        EditText user=new EditText(a);
        user.setHint("Username");
        user.setSingleLine(true);
        ShaiSheet.field(user);
        new ShaiSheet(a).heading("Whose Instant?").setView(user).setNegativeButton("Cancel",null)
            .setPositiveButton("Viewing date",(d,w)->{
                String name=user.getText().toString().trim().replaceFirst("^@","");
                if(!name.matches("[a-zA-Z0-9._]{1,30}")){toast(a,"Enter a username");return;}
                Calendar date=Calendar.getInstance();
                DatePicker picker=new DatePicker(new android.view.ContextThemeWrapper(a,
                        ScreenColors.current().background == android.graphics.Color.BLACK
                        ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light));
                picker.setMaxDate(System.currentTimeMillis());
                picker.setMinDate(System.currentTimeMillis()-364L*86400000L);
                ScrollView scroll=new ScrollView(a);
                scroll.addView(picker);
                new ShaiSheet(a).heading("Viewing date").setView(scroll)
                        .setNegativeButton("Cancel",null).setPositiveButton("Add Instant",(dialog,which)->{
                    picker.clearFocus();
                    if(!account.equals(ChatAccounts.active()))return;
                    date.set(picker.getYear(),picker.getMonth(),picker.getDayOfMonth());
                    try{
                        a.getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        JSONArray row=new JSONArray().put(name).put(date.getTimeInMillis()).put(u.toString());
                        a.getSharedPreferences(KEY,0).edit().putString(account+"/"+u,row.toString()).apply();
                        open(page,365);
                    }catch(RuntimeException ex){toast(a,"Choose a local file that allows persistent access.");}
                }).show();
            }).show();
    }
}
