package app.hushgram.extension.instagram.settings;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

public final class ShaiSheet extends Dialog {
    private final Activity owner;
    private final LinearLayout panel, actions;
    private final ScreenColors colors = ScreenColors.current();
    private final TextView title;
    private View content;
    private final int width;

    public static int dp(View v,int n){return Math.round(v.getResources().getDisplayMetrics().density*n);}
    public static GradientDrawable round(View v,int fill,int radius){
        GradientDrawable g=new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(v,radius));
        return g;
    }
    public static void field(EditText t){
        ScreenColors c=ScreenColors.current();
        t.setBackground(round(t,c.iconSurface,12));
        t.setTextColor(c.title);
        t.setHintTextColor(c.hint);
        t.setTextSize(16);
        t.setMinHeight(dp(t,48));
        t.setPadding(dp(t,14),0,dp(t,14),0);
    }
    public static TextView label(Activity a,String text,int size,int color){
        TextView t=new TextView(a);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(false);
        return t;
    }
    public ShaiSheet(Activity a){
        super(a,android.R.style.Theme_Material_Dialog_NoActionBar);
        owner=a;
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setGravity(Gravity.BOTTOM);
        w.setDimAmount(.52f);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        panel=new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        int gap=dp(panel,16);
        width=Math.min(dp(panel,520),a.getResources().getDisplayMetrics().widthPixels-2*gap);
        panel.setBackground(round(panel,colors.rows,24));
        panel.setPadding(gap,dp(panel,10),gap,gap);
        View grip=new View(a);
        grip.setBackground(round(grip,colors.outline,3));
        LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(panel,38),dp(panel,5));
        gp.gravity=Gravity.CENTER_HORIZONTAL;
        panel.addView(grip,gp);
        title=label(a,"",22,colors.title);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0,gap,0,gap);
        panel.addView(title,-1,-2);
        actions=new LinearLayout(a);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setPadding(0,dp(panel,10),0,0);
        panel.addView(actions,-1,-2);
        FrameLayout inset=new FrameLayout(a);
        inset.setPadding(0,0,0,dp(panel,12));
        inset.addView(panel,-1,-2);
        setContentView(inset);
        setCanceledOnTouchOutside(true);
    }
    @Override public void show(){
        if(owner.isFinishing() || owner.isDestroyed())return;
        super.show();
        getWindow().setLayout(width,ViewGroup.LayoutParams.WRAP_CONTENT);
    }
    public ShaiSheet heading(String text){title.setText(text);return this;}
    public ShaiSheet setView(View view){
        if(content!=null)panel.removeView(content);
        content=view;
        panel.addView(view,2,new LinearLayout.LayoutParams(-1,-2,1f));
        return this;
    }
    public ShaiSheet setMessage(String text){
        ScrollView scroll=new ScrollView(owner);
        TextView body=label(owner,text,16,colors.summary);
        body.setLineSpacing(dp(body,3),1f);
        scroll.addView(body);
        return setView(scroll);
    }
    private ShaiSheet action(String name,DialogInterface.OnClickListener listener,int id){
        boolean destructive=name.startsWith("Remove") || name.startsWith("Disable");
        boolean primary=id==-1 && !destructive;
        TextView t=label(owner,name,17,primary?Color.WHITE:destructive?0xFFFF453A:colors.heading);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create("sans-serif-medium",0));
        t.setMinHeight(dp(t,48));
        t.setBackground(round(t,primary?0xFF0066DB:Color.TRANSPARENT,14));
        t.setFocusable(true);
        t.setOnClickListener(v->{dismiss();if(listener!=null)listener.onClick(this,id);});
        actions.addView(t,id==-1?0:actions.getChildCount(),new LinearLayout.LayoutParams(-1,-2));
        return this;
    }
    public ShaiSheet setNegativeButton(String n,DialogInterface.OnClickListener l){return action(n,l,-2);}
    public ShaiSheet setNeutralButton(String n,DialogInterface.OnClickListener l){return action(n,l,-3);}
    public ShaiSheet setPositiveButton(String n,DialogInterface.OnClickListener l){return action(n,l,-1);}
    public ShaiSheet create(){return this;}
}
