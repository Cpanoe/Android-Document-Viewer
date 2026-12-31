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
    private int index, count, theme, font, effect;
    private boolean showing, isPdf, isDocx;
    private final int[] papers = {0xfff4eee0,0xfffaf9f6,0xffe3ead8,0xff1b1a17};
    private int ink() { return theme==3?0xffddd6c9:theme==2?0xff253024:0xff2b261f; }
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private SharedPreferences prefs() { return getSharedPreferences("reading", MODE_PRIVATE); }
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        effect=prefs().getInt("effect",1); theme = prefs().getInt("theme",0); font = prefs().getInt("font",17);
        shelf();
    }
    private TextView label(String s, int size, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL); return t;
    }

    private static class Book {
        String name; Uri uri;
        Book(String n,Uri u){name=n;uri=u;}
    }
    private void scan(Uri tree,String id,ArrayList<Book> books,HashSet<String> seen,int depth) {
        if(depth>12 || !seen.add(id)) return;
        Uri children=android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        String[] cols={"document_id","_display_name","mime_type"};
        try(android.database.Cursor c=getContentResolver().query(children,cols,null,null,null)) {
            if(c==null) return;
            while(c.moveToNext()) {
                String child=c.getString(0),name=c.getString(1),mime=c.getString(2);
                if("vnd.android.document/directory".equals(mime)) scan(tree,child,books,seen,depth+1);
                else if(name!=null && name.toLowerCase(Locale.ROOT).matches(".*[.](txt|pdf|docx)$"))
                    books.add(new Book(name,android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,child)));
            }
        }
    }

    private int accent(){return theme==3?0xffde6a57:0xffb23a2a;}
    private int card(){return theme==3?0xff23211d:theme==2?0xffeef3e6:0xfffbf7ec;}
    private int muted(){return theme==3?0xff9a9183:theme==2?0xff5f6d5c:0xff6e6455;}
    private int line(){return theme==3?0xff38352f:0xffded5c5;}
    private android.graphics.drawable.GradientDrawable shape(int color,int radius,int stroke){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();
        d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private TextView serif(String text,int size,int color){
        TextView v=label(text,size,color);v.setTypeface(Typeface.SERIF);return v;
    }
    private void rule(LinearLayout parent){
        View v=new View(this);v.setBackgroundColor(line());parent.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));
    }
    private void shelf() {
        showing=false;closeDocument();controls=null;
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);
        box.setPadding(dp(16),dp(16),dp(16),dp(12));box.setBackgroundColor(papers[theme]);setContentView(box);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);box.addView(head);
        LinearLayout titles=new LinearLayout(this);titles.setOrientation(1);
        head.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        TextView brand=serif("纸页 · 书架",21,ink());brand.setTypeface(Typeface.SERIF,Typeface.BOLD);titles.addView(brand);
        TextView meta=label("",12,muted());titles.addView(meta);
        TextView menu=label("⋮",26,ink());menu.setGravity(Gravity.CENTER);menu.setContentDescription("书架菜单");
        head.addView(menu,new LinearLayout.LayoutParams(dp(44),dp(44)));
        menu.setOnClickListener(v->{
            PopupMenu pop=new PopupMenu(this,v);
            pop.getMenu().add("选择文件夹");pop.getMenu().add("主页设置");pop.getMenu().add("关于纸页");
            pop.setOnMenuItemClickListener(item->{
                String t=item.getTitle().toString();
                if(t.equals("选择文件夹"))choose();else if(t.equals("主页设置"))homeSettings();
                else new AlertDialog.Builder(this).setTitle("纸页").setMessage("本地文档阅读器").setPositiveButton("关闭",null).show();
                return true;
            });pop.show();
        });
        String tree=prefs().getString("tree","");
        ArrayList<Book> books=new ArrayList<>();
        if(!tree.isEmpty())try{
            Uri t=Uri.parse(tree);scan(t,android.provider.DocumentsContract.getTreeDocumentId(t),books,new HashSet<>(),0);
        }catch(Exception e){message("请重新选择文件夹");}
        books.sort((a,b)->a.name.compareToIgnoreCase(b.name));
        meta.setText(books.size()+" 本 · "+(tree.isEmpty()?"未选择文件夹":"本地文件夹"));
        rule(box);
        if(books.isEmpty()){
            TextView empty=serif("选择文件夹，添加文档",17,muted());empty.setGravity(Gravity.CENTER);
            box.addView(empty,new LinearLayout.LayoutParams(-1,dp(120)));empty.setOnClickListener(v->choose());return;
        }
        ScrollView scroll=new ScrollView(this);box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(this);list.setOrientation(1);scroll.addView(list);
        int columns=getResources().getDisplayMetrics().widthPixels>=dp(600)?4:3;
        LinearLayout row=null;
        for(int i=0;i<books.size();i++){
            if(i%columns==0){row=new LinearLayout(this);list.addView(row);}
            Book b=books.get(i);
            LinearLayout cell=new LinearLayout(this);cell.setOrientation(1);cell.setPadding(dp(5),dp(12),dp(5),dp(8));
            row.addView(cell,new LinearLayout.LayoutParams(0,-2,1));
            FrameLayout stack=new FrameLayout(this);
            int w=(getResources().getDisplayMetrics().widthPixels-dp(32))/columns-dp(12);
            cell.addView(stack,new LinearLayout.LayoutParams(-1,Math.round(w*4f/3)));
            View back=new View(this);back.setBackground(shape(card(),5, line()));
            FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,-1);bp.leftMargin=dp(2);bp.topMargin=dp(3);stack.addView(back,bp);
            LinearLayout face=new LinearLayout(this);face.setOrientation(1);face.setGravity(Gravity.CENTER);
            face.setPadding(dp(8),dp(8),dp(8),dp(8));face.setBackground(shape(card(),5,line()));
            FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(-1,-1);fp.rightMargin=dp(2);fp.bottomMargin=dp(3);stack.addView(face,fp);
            TextView cover=serif(b.name.replaceFirst("[.][^.]+$",""),16,ink());
            cover.setGravity(Gravity.CENTER);cover.setMaxLines(5);cover.setTypeface(Typeface.SERIF,Typeface.BOLD);face.addView(cover);
            int progress=prefs().getInt("progress:"+b.uri,0);
            FrameLayout track=new FrameLayout(this);track.setBackgroundColor(line());track.setVisibility(prefs().getBoolean("showProgress",true)?View.VISIBLE:View.GONE);
            LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,dp(2));tp.topMargin=dp(8);cell.addView(track,tp);
            if(progress>0){View fill=new View(this);fill.setBackgroundColor(accent());
                track.addView(fill,new FrameLayout.LayoutParams(Math.max(1,(w-dp(4))*progress/100),-1));}
            String info=progress==0?"未读":"已读 "+progress+"%";
            if(prefs().getBoolean("showPages",false)) info+=" · "+(prefs().getInt("count:"+b.uri,0)>0?prefs().getInt("count:"+b.uri,0)+" 页":"页数未知");
            TextView percent=label(info,12,muted());cell.addView(percent);
            if(!prefs().getBoolean("showProgress",true) && !prefs().getBoolean("showPages",false))percent.setVisibility(View.GONE);
            else if(!prefs().getBoolean("showProgress",true))percent.setText(prefs().getInt("count:"+b.uri,0)>0?prefs().getInt("count:"+b.uri,0)+" 页":"页数未知");
            cell.setOnClickListener(v->{try{open(b.uri);}catch(Exception e){message("无法读取文档");}});
        }
        if(row!=null)while(row.getChildCount()<columns)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
    }
    private void homeSettings(){
        LinearLayout body=panelBody();
        Dialog d=sheet("主页设置",body);
        Switch progress=new Switch(this);progress.setText("显示阅读进度");progress.setTextColor(ink());
        progress.setChecked(prefs().getBoolean("showProgress",true));body.addView(progress);
        Switch pages=new Switch(this);pages.setText("显示总页数");pages.setTextColor(ink());
        pages.setChecked(prefs().getBoolean("showPages",false));body.addView(pages);
        TextView appearance=label("阅读外观",16,ink());body.addView(appearance,new LinearLayout.LayoutParams(-1,dp(48)));
        appearance.setOnClickListener(v->{d.dismiss();preferences(true);});
        progress.setOnCheckedChangeListener((v,on)->prefs().edit().putBoolean("showProgress",on).apply());
        pages.setOnCheckedChangeListener((v,on)->prefs().edit().putBoolean("showPages",on).apply());
        d.setOnDismissListener(x->shelf());
    }
    private void preferences(boolean home) {
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);
        panel.setPadding(dp(20),dp(12),dp(20),dp(12));
        panel.addView(label("翻页效果",16,ink()));
        RadioGroup modes=new RadioGroup(this);panel.addView(modes);
        String[] names={"\u65e0动画","\u7b80单滑动","\u4e66页翻转"};
        for(int i=0;i<3;i++){RadioButton b=new RadioButton(this);b.setId(200+i);b.setText(names[i]);modes.addView(b);}
        modes.check(200+effect);
        panel.addView(label("页面颜色",16,ink()));
        RadioGroup colors=new RadioGroup(this);panel.addView(colors);
        String[] colorsText={"\u6696纸","\u65e5间白","\u62a4眼绿","\u591c间"};
        for(int i=0;i<4;i++){RadioButton b=new RadioButton(this);b.setId(300+i);b.setText(colorsText[i]);colors.addView(b);}
        colors.check(300+theme);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("阅读外观").setView(scroll)
          .setNegativeButton("取消",null).setPositiveButton("应用",(d,w)->{
            effect=modes.getCheckedRadioButtonId()-200; theme=colors.getCheckedRadioButtonId()-300;
            prefs().edit().putInt("effect",effect).putInt("theme",theme).apply();
            if(home) shelf(); else { if(controls!=null && controls.getParent()==root)root.removeView(controls); controls=null;prepare(); }
          }).show();
    }
    private void choose() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),1);
    }
    @Override protected void onActivityResult(int r,int result,Intent data) {
        super.onActivityResult(r,result,data);
        if(r==1 && result==RESULT_OK && data!=null && data.getData()!=null) {
            Uri u=data.getData();
            try {getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
            prefs().edit().putString("tree",u.toString()).apply();shelf();
        }
    }
    private void open(Uri u) throws Exception {
        closeDocument(); isDocx=false; uri=u; title="文档";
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
        } else if(title.toLowerCase(Locale.ROOT).endsWith(".docx") || "application/vnd.openxmlformats-officedocument.wordprocessingml.document".equals(getContentResolver().getType(u))) {
            isDocx=true; content=readDocx(u);
        } else {
            try(InputStream in=getContentResolver().openInputStream(u); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buf=new byte[8192]; int n;
                while((n=in.read(buf))!=-1) { out.write(buf,0,n); if(out.size()>16000000) throw new IOException("too large"); }
                content=new String(out.toByteArray(),StandardCharsets.UTF_8);
                if(content.startsWith("\uFEFF")) content=content.substring(1);
            }
        }
        index=prefs().getInt("page:"+u,0);
        showing=true; root=new FrameLayout(this); page=new PageView();
        root.addView(page,new FrameLayout.LayoutParams(-1,-1)); setContentView(root);
        getWindow().getDecorView().post(() -> { if(showing && page.getWidth()>0) prepare(); });
    }

    private final HashMap<Integer,Bitmap> docImages=new HashMap<>();
    private final ArrayList<int[]> docHeadings=new ArrayList<>();
    private String readDocx(Uri u) throws Exception {
        HashMap<String,byte[]> entries=new HashMap<>();
        int total=0;
        try(InputStream stream=getContentResolver().openInputStream(u);
            java.util.zip.ZipInputStream zip=new java.util.zip.ZipInputStream(stream)){
            java.util.zip.ZipEntry entry;
            byte[] buf=new byte[8192];
            while((entry=zip.getNextEntry())!=null){
                String path=entry.getName();
                if(!path.equals("word/document.xml") && !path.equals("word/_rels/document.xml.rels") && !path.startsWith("word/media/"))continue;
                ByteArrayOutputStream out=new ByteArrayOutputStream();int n;
                while((n=zip.read(buf))!=-1){
                    total+=n;if(total>64000000)throw new IOException("Document too large");
                    out.write(buf,0,n);
                }
                entries.put(path,out.toByteArray());
            }
        }
        byte[] xml=entries.get("word/document.xml");
        if(xml==null)throw new IOException("Missing document");
        HashMap<String,String> rels=new HashMap<>();
        byte[] rel=entries.get("word/_rels/document.xml.rels");
        if(rel!=null){
            org.xmlpull.v1.XmlPullParser r=android.util.Xml.newPullParser();
            r.setInput(new ByteArrayInputStream(rel),null);
            for(int e=r.getEventType();e!=1;e=r.next())if(e==2 && "Relationship".equals(r.getName())){
                String id=r.getAttributeValue(null,"Id"),target=r.getAttributeValue(null,"Target");
                if(id!=null && target!=null && target.startsWith("media/"))rels.put(id,"word/"+target);
            }
        }
        StringBuilder result=new StringBuilder();docHeadings.clear();docImages.clear();
        org.xmlpull.v1.XmlPullParser p=android.util.Xml.newPullParser();
        p.setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
        p.setInput(new ByteArrayInputStream(xml),null);
        boolean inText=false,heading=false;int para=0;
        for(int e=p.getEventType();e!=1;e=p.next()){
            String name=p.getName();
            if(e==2){
                if("p".equals(name)){para=result.length();heading=false;}
                else if("pStyle".equals(name)){
                    String val=p.getAttributeValue(null,"val");
                    heading=val!=null && val.toLowerCase(Locale.ROOT).matches("heading[1-9]|title|标题[1-9]?");
                } else if("t".equals(name))inText=true;
                else if("tab".equals(name))result.append(' ');
                else if("br".equals(name))result.append('\n');
                else if("blip".equals(name)){
                    String id=p.getAttributeValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships","embed");
                    byte[] image=entries.get(rels.get(id));
                    if(image!=null){
                        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                        BitmapFactory.decodeByteArray(image,0,image.length,opt);
                        opt.inSampleSize=1;
                        while(opt.outWidth/opt.inSampleSize>1024 || opt.outHeight/opt.inSampleSize>1536)opt.inSampleSize*=2;
                        opt.inJustDecodeBounds=false;
                        Bitmap bmp=BitmapFactory.decodeByteArray(image,0,image.length,opt);
                        if(bmp!=null){docImages.put(result.length(),bmp);result.append('\uFFFC');}
                    }
                }
            }else if(e==4 && inText)result.append(p.getText());
            else if(e==3){
                if("t".equals(name))inText=false;
                else if("p".equals(name)){
                    if(heading && result.length()>para)docHeadings.add(new int[]{para,result.length()});
                    result.append("\n\n");
                }
            }
        }
        return result.toString();
    }
    private void prepare() {
        if(!showing || page.getWidth()==0 || page.getHeight()==0) return;
        if(!isPdf) {
            TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(Typeface.SERIF); paint.setTextSize(font*getResources().getDisplayMetrics().scaledDensity);
            int width=Math.min(dp(620),page.getWidth()-dp(48));
            String prefix=isDocx?"":title+"\n\n";
            SpannableString text=new SpannableString(prefix+content);
            int offset=prefix.length();
            for(java.util.Map.Entry<Integer,Bitmap> item:docImages.entrySet()){
                Bitmap bmp=item.getValue();
                android.graphics.drawable.BitmapDrawable drawable=new android.graphics.drawable.BitmapDrawable(getResources(),bmp);
                int maxW=Math.max(1,width-dp(8)),maxH=Math.max(dp(40),page.getHeight()-dp(120));
                float scale=Math.min(1f,Math.min(maxW/(float)bmp.getWidth(),maxH/(float)bmp.getHeight()));
                drawable.setBounds(0,0,Math.max(1,(int)(bmp.getWidth()*scale)),Math.max(1,(int)(bmp.getHeight()*scale)));
                int at=offset+item.getKey();
                text.setSpan(new android.text.style.ImageSpan(drawable),at,at+1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            for(int[] h:docHeadings){
                int a=offset+h[0],b=offset+h[1];
                if(b<=text.length() && b>a){
                    text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),a,b,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    text.setSpan(new android.text.style.RelativeSizeSpan(1.18f),a,b,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            int start=prefix.length();
            for(int pos=start;pos<text.length();) {
                int end=TextUtils.indexOf(text,'\n',pos);
                if(end<0)end=text.length();else end++;
                if(end>pos)text.setSpan(new android.text.style.LeadingMarginSpan.Standard(dp(font*2),0),pos,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                pos=end;
            }
            if(!isDocx && !title.isEmpty())text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if(!isDocx && !title.isEmpty())text.setSpan(new android.text.style.RelativeSizeSpan(1.24f),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            StaticLayout.Builder builder=StaticLayout.Builder.obtain(text,0,text.length(),paint,Math.max(1,width));
            if(Build.VERSION.SDK_INT>=26)builder.setJustificationMode(android.text.Layout.JUSTIFICATION_MODE_INTER_WORD);
            layout=builder
                .setLineSpacing(0,new float[]{1.72f,1.95f,2.25f}[Math.max(0,Math.min(2,prefs().getInt("leading",1)))]).setIncludePad(true).build();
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
        prefs().edit().putString("uri",uri.toString()).putInt("count:"+uri,count).putInt("page:"+uri,index).putInt("progress:"+uri,count==0?0:Math.round(100f*(index+1)/count)).putInt("page",index).putInt("theme",theme).putInt("font",font).apply();
        page.invalidate(); updateStatus();
    }
    private void move(int delta) {
        int next=Math.max(0,Math.min(count-1,index+delta));
        if(next!=index) {
            Bitmap old=null;
            if(effect==2 && page.getWidth()>0 && page.getHeight()>0) {
                try {old=Bitmap.createBitmap(page.getWidth(),page.getHeight(),Bitmap.Config.ARGB_8888);
                    page.draw(new Canvas(old));} catch(OutOfMemoryError ignored) {old=null;}
            }
            index=next; render();
            if(effect==1) {
                page.setTranslationX(delta>0?page.getWidth()*0.35f:-page.getWidth()*0.35f);
                page.setAlpha(0.65f);page.animate().translationX(0).alpha(1f).setDuration(180).start();
            } else if(old!=null) {
                Bitmap snapshot=old;
                View fold=new View(this) {
                    float fraction=0;
                    Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
                    @Override protected void onDraw(Canvas c) {
                        float width=getWidth(), height=getHeight();
                        float remaining=(float)Math.cos(fraction*Math.PI/2);
                        float edge=width*remaining;
                        int save=c.save();
                        if(delta<0) {c.translate(width,0);c.scale(-1,1);}
                        c.clipRect(0,0,edge,height);
                        if(delta<0) {c.translate(edge,0);c.scale(-1,1);}
                        else c.scale(remaining,1);
                        if(delta<0) c.scale(remaining,1);
                        c.drawBitmap(snapshot,null,new RectF(0,0,width,height),paint);
                        c.restoreToCount(save);
                        float x=delta>0?edge:width-edge;
                        paint.setShader(new LinearGradient(x-dp(18),0,x+dp(18),0,
                          0x00333333,0x66333333,Shader.TileMode.CLAMP));
                        c.drawRect(Math.max(0,x-dp(18)),0,Math.min(width,x+dp(18)),height,paint);
                        paint.setShader(null);
                    }
                };
                FrameLayout host=root;host.addView(fold,new FrameLayout.LayoutParams(-1,-1));
                android.animation.ValueAnimator anim=android.animation.ValueAnimator.ofFloat(0,1);
                anim.setDuration(320);
                anim.addUpdateListener(v->{
                    try {java.lang.reflect.Field f=fold.getClass().getDeclaredField("fraction");f.setAccessible(true);f.setFloat(fold,(Float)v.getAnimatedValue());fold.invalidate();}
                    catch(Exception ignored){}
                });
                anim.addListener(new android.animation.AnimatorListenerAdapter(){
                    @Override public void onAnimationEnd(android.animation.Animator a){host.removeView(fold);snapshot.recycle();}
                });anim.start();
            }
        }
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
            if(controls!=null && controls.getParent()==root)return;
            p.setColor(muted()); p.setTextSize(dp(12)); p.setTypeface(Typeface.SANS_SERIF);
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

    private View chromeTop;
    private Dialog sheet(String name,LinearLayout body){
        Dialog d=new Dialog(this);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);
        panel.setPadding(dp(20),dp(12),dp(20),dp(20));panel.setBackground(shape(card(),16,0));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);panel.addView(head);
        TextView title=serif(name,21,ink());title.setTypeface(Typeface.SERIF,Typeface.BOLD);
        head.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView close=label("×",26,muted());close.setGravity(Gravity.CENTER);close.setContentDescription("关闭");
        head.addView(close,new LinearLayout.LayoutParams(dp(44),dp(44)));close.setOnClickListener(v->d.dismiss());
        rule(panel);
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        d.setContentView(panel);
        Window w=d.getWindow();if(w!=null){
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setGravity(Gravity.BOTTOM);w.setLayout(-1,-2);
        }
        d.show();return d;
    }
    private LinearLayout panelBody(){
        LinearLayout b=new LinearLayout(this);b.setOrientation(1);b.setPadding(0,dp(12),0,dp(8));return b;
    }
    private void hideChrome(){
        if(controls!=null && controls.getParent()==root)root.removeView(controls);
        if(chromeTop!=null && chromeTop.getParent()==root)root.removeView(chromeTop);
        controls=null;chromeTop=null;
    }
    private void toggle(){
        if(controls!=null && controls.getParent()==root){hideChrome();return;}
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(papers[theme]);top.setElevation(dp(4));chromeTop=top;
        TextView back=label("‹",30,ink());back.setGravity(Gravity.CENTER);back.setContentDescription("返回书架");
        top.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));back.setOnClickListener(v->shelf());
        TextView name=serif(title,15,ink());name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(name,new LinearLayout.LayoutParams(0,dp(48),1));
        root.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        controls=panelBody();controls.setPadding(dp(20),dp(12),dp(20),dp(12));
        controls.setBackgroundColor(papers[theme]);controls.setElevation(dp(8));
        status=label("",14,muted());controls.addView(status);updateStatus();
        SeekBar seek=new SeekBar(this);seek.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(accent()));
        seek.setMax(Math.max(1,count-1));seek.setProgress(index);controls.addView(seek,new LinearLayout.LayoutParams(-1,dp(44)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int v,boolean user){if(user&&v<count){index=v;render();}}
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        rule(controls);
        LinearLayout row=new LinearLayout(this);controls.addView(row);
        button(row,"目录",()->contents());button(row,"跳页",()->jump());button(row,"设置",()->settings());
        root.addView(controls,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
    }
    private void updateStatus(){
        if(status!=null)status.setText("第 "+(index+1)+" / "+Math.max(1,count)+" 页                                      "+(count==0?0:Math.round(100f*(index+1)/count))+"%");
    }
    private void button(LinearLayout row,String text,Runnable action){
        TextView b=label(text,16,ink());b.setGravity(Gravity.CENTER);
        row.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));b.setOnClickListener(v->action.run());
    }
    private void jump(){
        LinearLayout body=panelBody();body.addView(label("共 "+count+" 页，当前第 "+(index+1)+" 页",14,muted()));
        ScrollView unused=null;
        LinearLayout row=null;Dialog[] ref=new Dialog[1];
        for(int i=0;i<count;i++){
            if(i%5==0){row=new LinearLayout(this);body.addView(row);}
            final int n=i;TextView b=label(""+(i+1),16,i==index?0xfffff9f0:ink());
            b.setGravity(Gravity.CENTER);b.setBackground(shape(i==index?accent():card(),8,line()));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(b,lp);
            b.setOnClickListener(v->{index=n;render();if(ref[0]!=null)ref[0].dismiss();hideChrome();});
        }
        if(row!=null)while(row.getChildCount()<5)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        ref[0]=sheet("跳页",body);
    }
    private void contents(){
        LinearLayout body=panelBody();Dialog[] ref=new Dialog[1];
        for(int i=0;i<count;i++){
            final int n=i;boolean current=i==index;
            String snippet="第 "+(i+1)+" 页";
            if(!isPdf && layout!=null && i<starts.size()){
                int off=layout.getLineStart(starts.get(i));
                String part=layout.getText().subSequence(off,Math.min(layout.getText().length(),off+28)).toString().replace('\n',' ').trim();
                if(!part.isEmpty())snippet=part;
            }
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            if(current)row.setBackgroundColor(theme==3?0xff322521:0xfff2e4d7);
            body.addView(row,new LinearLayout.LayoutParams(-1,dp(46)));
            TextView num=label(String.format(Locale.ROOT,"%02d",i+1),13,current?accent():muted());row.addView(num,new LinearLayout.LayoutParams(dp(32),-1));
            TextView text=serif(snippet,15,current?accent():ink());text.setSingleLine();text.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(text,new LinearLayout.LayoutParams(0,-1,1));
            if(current)row.addView(label("在读",12,accent()));
            row.setOnClickListener(v->{index=n;render();if(ref[0]!=null)ref[0].dismiss();hideChrome();});rule(body);
        }
        ref[0]=sheet("目录",body);
    }
    private void settings(){
        LinearLayout body=panelBody();
        TextView size=label("字号  "+font+" sp",16,ink());body.addView(size);
        SeekBar bar=new SeekBar(this);bar.setMax(9);bar.setProgress(Math.max(0,Math.min(9,font-15)));bar.setEnabled(!isPdf);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));bar.setThumbTintList(android.content.res.ColorStateList.valueOf(accent()));body.addView(bar);
        TextView preview=serif("人应该怎样度过一生\n把时间花在值得的人和事上。",font,ink());
        preview.setPadding(dp(16),dp(12),dp(16),dp(12));preview.setBackground(shape(card(),8,line()));body.addView(preview);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int v,boolean user){if(user){font=15+v;size.setText("字号  "+font+" sp");preview.setTextSize(font);prefs().edit().putInt("font",font).apply();}}
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){if(!isPdf)prepare();}
        });
        body.addView(label("行距",16,ink()));
        RadioGroup leading=new RadioGroup(this);leading.setOrientation(0);body.addView(leading);
        String[] ls={"紧凑","标准","宽松"};int selected=prefs().getInt("leading",1);
        for(int i=0;i<3;i++){RadioButton b=new RadioButton(this);b.setId(400+i);b.setText(ls[i]);leading.addView(b);b.setChecked(i==selected);}
        leading.setOnCheckedChangeListener((g,id)->{prefs().edit().putInt("leading",id-400).apply();prepare();});
        body.addView(label("纸色",16,ink()));
        RadioGroup colors=new RadioGroup(this);colors.setOrientation(0);body.addView(colors);
        String[] cs={"米白","日间白","护眼","夜间"};
        for(int i=0;i<4;i++){RadioButton b=new RadioButton(this);b.setId(500+i);b.setText(cs[i]);colors.addView(b);b.setChecked(i==theme);}
        Dialog d=sheet("阅读设置",body);
        colors.setOnCheckedChangeListener((g,id)->{theme=id-500;prefs().edit().putInt("theme",theme).apply();d.dismiss();hideChrome();prepare();});
        d.setOnDismissListener(x->{hideChrome();if(showing)prepare();});
    }
    private void message(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void closeDocument(){
        if(pdf!=null){pdf.close();pdf=null;} if(descriptor!=null){try{descriptor.close();}catch(Exception ignored){} descriptor=null;}
        if(bitmap!=null){bitmap.recycle();bitmap=null;} layout=null;content="";starts.clear();docImages.clear();docHeadings.clear();
    }
    @Override public void onBackPressed(){
        if(showing && controls!=null && controls.getParent()==root){hideChrome();return;}
        if(showing){shelf();return;} super.onBackPressed();
    }
    @Override protected void onDestroy(){closeDocument();super.onDestroy();}
}
