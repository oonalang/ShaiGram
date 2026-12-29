package app.hushgram.extension.instagram.settings;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import java.util.*;
import java.text.DateFormat;
import org.json.JSONArray;
import app.hushgram.extension.instagram.direct.ChatAccounts;

public final class SavedInstants {
    public static void published(Context context,String account,String owner,long viewed,String item) {
        if (account==null || account.isEmpty() || item==null || !item.startsWith("content://")) return;
        JSONArray row=new JSONArray().put(owner).put(viewed).put(item).put(false);
        context.getSharedPreferences(KEY,0).edit().putString(account+"/"+item,row.toString()).apply();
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
        LinearLayout filters=new LinearLayout(a);
        ScreenColors colors=ScreenColors.current();
        int pad=ShaiSheet.dp(box,12);
        filters.setPadding(6,6,6,6);
        filters.setBackground(ShaiSheet.round(box,colors.iconSurface,13));
        box.addView(filters);
        ListView list=new ListView(a);
        ArrayList<String> labels=new ArrayList<>();
        for(JSONArray r:rows)labels.add((r.optString(0).isEmpty()?"Instant":"@"+r.optString(0))+"   ·   "+DateFormat.getDateInstance().format(new Date(r.optLong(1))));
        if(rows.isEmpty())labels.add("No saved Instants in this range");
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
        ShaiSheet dialog=new ShaiSheet(a).heading("Saved Instants").setView(box)
            .setNegativeButton("Close",null).setPositiveButton("Add file",(d,w)->{
                if(!account.equals(ChatAccounts.active()))return;
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","video/*"})
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try{page.startActivityForResult(pick,PICK);}catch(RuntimeException ex){toast(a,"File picker unavailable");}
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
