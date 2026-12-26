package cn.zhiye.reader;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

public class ReaderActivity extends Activity {
    private FrameLayout root;
    private LinearLayout controls;
    private PageView page;
    private TextView status;
    private PdfRenderer pdf;
    private ParcelFileDescriptor descriptor;
    private Bitmap bitmap;
    private StaticLayout layout;
    private String content = "", title = "";
    private Uri uri;
    private final ArrayList<Integer> starts = new ArrayList<>();
    private final ArrayList<String> headings = new ArrayList<>();
    private int index, count, theme, font;
    private boolean showing, isPdf;
    private final int[] papers = {0xfff4eddd,0xfffaf9f6,0xffdce8d5,0xff202421};
    private int ink() { return theme == 3 ? 0xffe5e5db : 0xff302b24; }
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private SharedPreferences prefs() { return getSharedPreferences("reading", MODE_PRIVATE); }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        theme = prefs().getInt("theme",0); font = prefs().getInt("font",20);
        String last = prefs().getString("uri","");
        if (!last.isEmpty()) {
            try { open(Uri.parse(last)); return; } catch (Exception ignored) { closeDocument(); }
        }
        shelf();
    }
    private TextView label(String s, int size, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL); return t;
    }
    private void shelf() {
        showing = false; closeDocument();
        LinearLayout box = new LinearLayout(this); box.setOrientation(1);
        box.setPadding(dp(28),dp(60),dp(28),dp(24)); box.setBackgroundColor(papers[theme]); setContentView(box);
        TextView brand = label("纸页",38,ink()); brand.setTypeface(Typeface.SERIF); box.addView(brand);
        TextView subtitle = label("留一处安静，读一段文字。",16,ink()); box.addView(subtitle);
        Button pick = new Button(this); pick.setText("打开文档"); box.addView(pick);
        pick.setOnClickListener(v -> choose());
        String last = prefs().getString("uri","");
        if (!last.isEmpty()) {
            Button resume = new Button(this); resume.setText("继续上次阅读"); box.addView(resume);
            resume.setOnClickListener(v -> { try { open(Uri.parse(last)); } catch(Exception e) { message("无法打开上次文档，请重新选择"); } });
        }
        box.addView(label("支持 TXT 和 PDF",14,ink()));
    }
    private void choose() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*"); i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"text/plain","application/pdf"});
        startActivityForResult(i,1);
    }
    @Override protected void onActivityResult(int r,int result,Intent data) {
        super.onActivityResult(r,result,data);
        if(r == 1 && result == RESULT_OK && data != null && data.getData()!=null) {
            Uri u = data.getData();
            try { getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored) {}
            try { open(u); } catch(Exception e) { shelf(); message("无法读取文档"); }
        }
    }
    private void open(Uri u) throws Exception {
        closeDocument(); uri=u; title="文档";
        try(android.database.Cursor c=getContentResolver().query(u,null,null,null,null)) {
            if(c!=null && c.moveToFirst()) {
                int col=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if(col>=0) title=c.getString(col);
            }
        } catch(Exception ignored) {}
        isPdf = "application/pdf".equals(getContentResolver().getType(u)) || title.toLowerCase(Locale.ROOT).endsWith(".pdf");
        if(isPdf) {
            descriptor=getContentResolver().openFileDescriptor(u,"r");
            pdf=new PdfRenderer(descriptor); count=pdf.getPageCount();
        } else {
            try(InputStream in=getContentResolver().openInputStream(u); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buf=new byte[8192]; int n;
                while((n=in.read(buf))!=-1) { out.write(buf,0,n); if(out.size()>16000000) throw new IOException("too large"); }
                content=new String(out.toByteArray(),StandardCharsets.UTF_8);
                if(content.startsWith("\uFEFF")) content=content.substring(1);
            }
        }
        index=prefs().getString("uri","").equals(u.toString()) ? prefs().getInt("page",0) : 0;
        showing=true; root=new FrameLayout(this); page=new PageView();
        root.addView(page,new FrameLayout.LayoutParams(-1,-1)); setContentView(root);
        getWindow().getDecorView().post(() -> { if(showing && page.getWidth()>0) prepare(); });
    }
    private void prepare() {
        if(!showing || page.getWidth()==0 || page.getHeight()==0) return;
        if(!isPdf) {
            TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(Typeface.SERIF); paint.setTextSize(font*getResources().getDisplayMetrics().scaledDensity);
            int width=Math.min(dp(620),page.getWidth()-dp(48));
            layout=StaticLayout.Builder.obtain(content,0,content.length(),paint,Math.max(1,width))
                .setLineSpacing(dp(5),1.12f).setIncludePad(true).build();
            starts.clear(); starts.add(0);
            int top=0, height=Math.max(dp(40),page.getHeight()-dp(88));
            for(int line=0;line<layout.getLineCount();line++) {
                int y=layout.getLineTop(line);
                if(y-top>=height && line>0) { starts.add(line); top=y; }
            }
            count=starts.size();
        }
        index=Math.max(0,Math.min(index,Math.max(0,count-1)));
        render();
    }
    private void render() {
        if(isPdf && pdf!=null && count>0) {
            if(bitmap!=null) { bitmap.recycle(); bitmap=null; }
            try(PdfRenderer.Page p=pdf.openPage(index)) {
                int w=Math.min(2048,Math.max(1,page.getWidth()));
                int h=Math.min(3072,Math.max(1,(int)((float)w*p.getHeight()/p.getWidth())));
                bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE); p.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            } catch(Exception ignored) {}
        }
        prefs().edit().putString("uri",uri.toString()).putInt("page",index).putInt("theme",theme).putInt("font",font).apply();
        page.invalidate(); updateStatus();
    }
    private void move(int delta) {
        int next=Math.max(0,Math.min(count-1,index+delta));
        if(next!=index) { index=next; render(); }
    }
    private class PageView extends View {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        float downX,downY;
        PageView(){super(ReaderActivity.this); setContentDescription("阅读页面，点击显示阅读设置");}
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
            super.onSizeChanged(w,h,oldw,oldh); if(showing) post(() -> prepare());
        }
        @Override protected void onDraw(Canvas c) {
            c.drawColor(papers[theme]);
            if(isPdf && bitmap!=null) {
                float scale=Math.min((getWidth()-dp(24))/(float)bitmap.getWidth(),(getHeight()-dp(64))/(float)bitmap.getHeight());
                float w=bitmap.getWidth()*scale,h=bitmap.getHeight()*scale;
                float x=(getWidth()-w)/2,y=(getHeight()-h)/2;
                p.setColor(Color.WHITE); c.drawBitmap(bitmap,null,new RectF(x,y,x+w,y+h),p);
            } else if(layout!=null && index<starts.size()) {
                int line=starts.get(index), y=layout.getLineTop(line);
                int end=index+1<starts.size()?layout.getLineTop(starts.get(index+1)):layout.getHeight();
                int save=c.save();
                float x=(getWidth()-layout.getWidth())/2f;
                c.clipRect(x,dp(36),x+layout.getWidth(),dp(36)+end-y);
                c.translate(x,dp(36)-y); layout.getPaint().setColor(ink()); layout.draw(c); c.restoreToCount(save);
            }
            p.setColor(ink()); p.setTextSize(dp(12)); p.setTypeface(Typeface.SANS_SERIF);
            String s=(index+1)+" / "+Math.max(1,count);
            c.drawText(s,(getWidth()-p.measureText(s))/2,getHeight()-dp(16),p);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if(e.getAction()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();return true;}
            if(e.getAction()==MotionEvent.ACTION_UP){
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(Math.abs(dx)>dp(40) && Math.abs(dx)>Math.abs(dy)) move(dx<0?1:-1);
                else if(Math.abs(dx)<dp(15)&&Math.abs(dy)<dp(15)) toggle();
                return true;
            } return true;
        }
    }
    private void toggle() {
        if(controls!=null && controls.getParent()==root) {root.removeView(controls);controls=null;return;}
        controls=new LinearLayout(this); controls.setOrientation(1); controls.setPadding(dp(20),dp(16),dp(20),dp(20));
        controls.setBackgroundColor(papers[theme]); controls.setElevation(dp(8));
        status=label("",15,ink()); controls.addView(status); updateStatus();
        SeekBar seek=new SeekBar(this); seek.setMax(Math.max(1,count-1)); seek.setProgress(index); controls.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int v,boolean user){if(user && v<count){index=v;render();}}
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        LinearLayout row=new LinearLayout(this); controls.addView(row);
        button(row,"目录",()->contents()); button(row,"跳页",()->jump()); button(row,"设置",()->settings());
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM); root.addView(controls,lp);
    }
    private void updateStatus() { if(status!=null) status.setText("第 "+(index+1)+" / "+Math.max(1,count)+" 页    "+(count==0?0:Math.round(100f*(index+1)/count))+"%"); }
    private void button(LinearLayout row,String name,Runnable action) {
        Button b=new Button(this); b.setText(name); row.addView(b,new LinearLayout.LayoutParams(0,dp(48),1)); b.setOnClickListener(v->action.run());
    }
    private void jump() {
        EditText field=new EditText(this); field.setInputType(2); field.setHint("页码");
        new AlertDialog.Builder(this).setTitle("跳转页面").setView(field).setNegativeButton("取消",null)
            .setPositiveButton("跳转",(d,w)->{try{int n=Integer.parseInt(field.getText().toString()); if(n>=1&&n<=count){index=n-1;render();}else message("页码超出范围");}catch(Exception e){message("请输入页码");}}).show();
    }
    private void contents() {
        ArrayList<String> names=new ArrayList<>(); ArrayList<Integer> pages=new ArrayList<>();
        if(!isPdf && layout!=null) {
            Matcher m=Pattern.compile("(?m)^\\s*(第[一二三四五六七八九十百0-9]+[章节回卷部][^\\n]{0,40}|Chapter [0-9]+[^\\n]{0,40})").matcher(content);
            while(m.find() && names.size()<500) {
                int line=layout.getLineForOffset(m.start());
                int pg=Collections.binarySearch(starts,line); if(pg<0) pg=-pg-2;
                names.add(m.group().trim()); pages.add(Math.max(0,pg));
            }
        }
        if(names.isEmpty()) for(int i=0;i<count;i++){names.add("第 "+(i+1)+" 页");pages.add(i);}
        new AlertDialog.Builder(this).setTitle("文档目录").setItems(names.toArray(new String[0]),(d,w)->{index=pages.get(w);render();}).setNegativeButton("关闭",null).show();
    }
    private void settings() {
        LinearLayout panel=new LinearLayout(this); panel.setOrientation(1); panel.setPadding(dp(24),dp(8),dp(24),dp(8));
        panel.addView(label("页面颜色",16,ink()));
        RadioGroup group=new RadioGroup(this); panel.addView(group);
        String[] labels={"暖纸","日间白","护眼绿","夜间"};
        for(int i=0;i<4;i++){RadioButton b=new RadioButton(this);b.setId(100+i);b.setText(labels[i]);group.addView(b);b.setChecked(i==theme);}
        TextView size=label("字号 "+font,16,ink()); panel.addView(size);
        SeekBar bar=new SeekBar(this);bar.setMax(16);bar.setProgress(font-14);panel.addView(bar);
        bar.setEnabled(!isPdf);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int v,boolean user){size.setText("字号 "+(v+14));}
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        new AlertDialog.Builder(this).setTitle("阅读设置").setView(panel).setNegativeButton("取消",null)
            .setPositiveButton("应用",(d,w)->{int id=group.getCheckedRadioButtonId();if(id>=100)theme=id-100;font=14+bar.getProgress();
            root.removeView(controls);controls=null;prepare();}).show();
    }
    private void message(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void closeDocument(){
        if(pdf!=null){pdf.close();pdf=null;} if(descriptor!=null){try{descriptor.close();}catch(Exception ignored){} descriptor=null;}
        if(bitmap!=null){bitmap.recycle();bitmap=null;} layout=null;content="";starts.clear();
    }
    @Override public void onBackPressed(){
        if(showing && controls!=null && controls.getParent()==root){toggle();return;}
        if(showing){shelf();return;} super.onBackPressed();
    }
    @Override protected void onDestroy(){closeDocument();super.onDestroy();}
}
