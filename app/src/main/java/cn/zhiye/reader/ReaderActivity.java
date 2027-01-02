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
    private int index, count, theme, font, effect, pendingAnchor=-1;
    private boolean showing, isPdf, isDocx, pdfReflow;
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

    private String activeShelf="";
    private ArrayList<String> shelfNames(){
        ArrayList<String> names=new ArrayList<>();
        try{org.json.JSONArray a=new org.json.JSONArray(prefs().getString("shelves","[]"));
            for(int i=0;i<a.length();i++)names.add(a.getString(i));}catch(Exception ignored){}
        return names;
    }
    private void saveShelves(ArrayList<String> names){
        prefs().edit().putString("shelves",new org.json.JSONArray(names).toString()).apply();
    }
    private void newShelf(){newShelf("");}
    private void newShelf(String parent){
        Dialog dialog=new Dialog(this);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);
        panel.setPadding(dp(20),dp(8),dp(20),dp(26));panel.setBackground(shape(card(),16,line()));
        View grip=new View(this);grip.setBackground(shape(muted(),2,0));
        LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(32),dp(4));gp.gravity=Gravity.CENTER_HORIZONTAL;
        panel.addView(grip,gp);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(header,new LinearLayout.LayoutParams(-1,dp(48)));
        TextView title=serif("新建书架",19,ink());title.setTypeface(Typeface.SERIF,Typeface.BOLD);
        header.addView(title,new LinearLayout.LayoutParams(0,-1,1));
        TextView close=label("×",24,muted());close.setGravity(Gravity.CENTER);close.setContentDescription("关闭");
        header.addView(close,new LinearLayout.LayoutParams(dp(44),dp(44)));close.setOnClickListener(v->dialog.dismiss());
        LinearLayout meta=new LinearLayout(this);meta.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(meta,new LinearLayout.LayoutParams(-1,dp(32)));
        meta.addView(label("书架名称",12,muted()),new LinearLayout.LayoutParams(0,-1,1));
        TextView counter=label("",12,muted());counter.setTypeface(Typeface.MONOSPACE);meta.addView(counter);
        ArrayList<String> existing=shelfNames();
        String defaultName="新书架";
        for(int n=2;existing.contains(defaultName);n++)defaultName="新书架 "+n;
        EditText input=new EditText(this);input.setSingleLine();input.setHint("例如：睡前读物");
        input.setTypeface(Typeface.SERIF,Typeface.BOLD);input.setTextSize(17);input.setTextColor(ink());
        input.setHintTextColor(muted());input.setPadding(dp(14),0,dp(14),0);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.setText(defaultName);input.selectAll();
        panel.addView(input,new LinearLayout.LayoutParams(-1,dp(50)));
        TextView helper=label("",12,muted());
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.setMargins(0,dp(8),0,dp(16));panel.addView(helper,hp);
        LinearLayout buttons=new LinearLayout(this);panel.addView(buttons,new LinearLayout.LayoutParams(-1,dp(48)));
        TextView cancel=label("取消",15,ink());cancel.setGravity(Gravity.CENTER);cancel.setBackground(shape(card(),10,line()));
        buttons.addView(cancel,new LinearLayout.LayoutParams(0,-1,1));cancel.setOnClickListener(v->dialog.dismiss());
        TextView create=label("创建",15,0xfffff9f0);create.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-1,1);cp.leftMargin=dp(10);buttons.addView(create,cp);
        Runnable validate=()->{
            String name=input.getText().toString().trim();
            int length=name.codePointCount(0,name.length());
            boolean duplicate=existing.contains(name),error=duplicate || length>12,valid=!name.isEmpty() && !error;
            counter.setText(length+"/12");counter.setTextColor(length>12?accent():muted());
            helper.setText(length>12?"最多 12 个字，现在 "+length+" 个。":duplicate?"已有同名书架，换一个名字。":name.isEmpty()?"给书架起个名字。":"1–12 个字，不能和已有书架重名。");
            helper.setTextColor(error?accent():muted());
            input.setBackground(shape(papers[theme],10,error || input.hasFocus()?accent():line()));
            create.setEnabled(valid);create.setTextColor(valid?0xfffff9f0:muted());
            create.setBackground(shape(valid?accent():line(),10,valid?0:line()));
        };
        Runnable submit=()->{
            if(!create.isEnabled())return;
            String name=input.getText().toString().trim();
            ArrayList<String> names=shelfNames();
            if(names.contains(name)){validate.run();return;}
            names.add(name);saveShelves(names);
            prefs().edit().putString("parent:"+name,parent).putBoolean("expanded:"+parent,true).apply();
            dialog.dismiss();shelf();message("已新建书架「"+name+"」");
        };
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){validate.run();}
            public void afterTextChanged(Editable e){}
        });
        input.setOnFocusChangeListener((v,focused)->validate.run());
        create.setOnClickListener(v->submit.run());
        input.setOnEditorActionListener((v,id,event)->{
            if(id==android.view.inputmethod.EditorInfo.IME_ACTION_DONE){submit.run();return true;}return false;
        });
        dialog.setContentView(panel);
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setGravity(Gravity.BOTTOM);window.setLayout(-1,-2);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            window.setDimAmount(.42f);
        }
        dialog.show();input.requestFocus();validate.run();
        panel.setTranslationY(dp(180));panel.animate().translationY(0).setDuration(240)
          .setInterpolator(new android.view.animation.PathInterpolator(.2f,.8f,.25f,1f)).start();
    }
    private void moveToShelf(Book book){
        ArrayList<String> names=shelfNames();names.add(0,"全部文档");
        new AlertDialog.Builder(this).setTitle("移到书架").setItems(names.toArray(new String[0]),(d,w)->{
            prefs().edit().putString("shelf:"+book.uri,w==0?"":names.get(w)).apply();shelf();
        }).setNeutralButton("新建书架",(d,w)->newShelf()).setNegativeButton("取消",null).show();
    }
    private void shelfStrip(LinearLayout box){
        HorizontalScrollView scroll=new HorizontalScrollView(this);scroll.setHorizontalScrollBarEnabled(false);
        box.addView(scroll,new LinearLayout.LayoutParams(-1,dp(82)));
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);scroll.addView(row);
        ArrayList<String> names=shelfNames();names.add(0,"全部文档");
        for(int i=0;i<names.size();i++){
            String name=names.get(i),key=i==0?"":name;
            LinearLayout tile=new LinearLayout(this);tile.setOrientation(1);tile.setGravity(Gravity.CENTER);
            tile.setBackground(shape(card(),8,key.equals(activeShelf)?accent():line()));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(88),dp(70));lp.rightMargin=dp(8);row.addView(tile,lp);
            ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.shelf_folder);
            icon.setColorFilter(key.equals(activeShelf)?accent():muted());
            tile.addView(icon,new LinearLayout.LayoutParams(dp(32),dp(32)));
            TextView title=label(name,12,ink());title.setGravity(Gravity.CENTER);title.setSingleLine();tile.addView(title);
            tile.setOnClickListener(v->{activeShelf=key;shelf();});
            if(i>0)tile.setOnLongClickListener(v->{
                new AlertDialog.Builder(this).setTitle(name).setMessage("移除书架分类，保留文档？")
                  .setNegativeButton("取消",null).setPositiveButton("移除",(d,w)->{
                    ArrayList<String> n=shelfNames();n.remove(name);saveShelves(n);
                    for(Map.Entry<String,?> e:prefs().getAll().entrySet())
                        if(e.getKey().startsWith("shelf:") && name.equals(e.getValue()))prefs().edit().remove(e.getKey()).apply();
                    activeShelf="";shelf();
                  }).show();return true;
            });
        }
        TextView add=label("+",26,accent());add.setGravity(Gravity.CENTER);
        row.addView(add,new LinearLayout.LayoutParams(dp(44),dp(44)));add.setContentDescription("新建书架");
        add.setOnClickListener(v->newShelf());
    }
    private void exportChoice(){
        new AlertDialog.Builder(this).setTitle("导出书架")
          .setItems(new String[]{"带阅读进度条","不带阅读进度条"},(d,w)->{
            exportProgress=w==0;
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/zip");i.putExtra(Intent.EXTRA_TITLE,"纸页书架备份.zip");startActivityForResult(i,2);
          }).setNegativeButton("取消",null).show();
    }
    private boolean exportProgress;
    private void importChoice(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");startActivityForResult(i,3);
    }
    private void transfer(Uri u,boolean exporting){
        String tree=prefs().getString("tree","");
        
        boolean withProgress=exportProgress;
        new Thread(()->{
            String error=null;
            try{
                ShelfBackup backup=new ShelfBackup(this,prefs());
                if(exporting){
                    ArrayList<Book> books=new ArrayList<>();
                    if(!tree.isEmpty()){
                        Uri t=Uri.parse(tree);scan(t,android.provider.DocumentsContract.getTreeDocumentId(t),books,new HashSet<>(),0);
                    }
                    addLocalBooks(books);
                    books.sort((a,b)->a.name.compareToIgnoreCase(b.name));
                    LinkedHashMap<Uri,String> map=new LinkedHashMap<>();
                    for(Book b:books)map.put(b.uri,b.name);
                    backup.exportTo(u,map,withProgress);
                }else backup.importFrom(u,null);
            }catch(Exception e){error=e.getClass().getSimpleName()+": "+String.valueOf(e.getMessage());}
            final String failure=error;
            runOnUiThread(()->{
                if(failure==null)message(exporting?"导出完成":"导入完成");
                else new AlertDialog.Builder(this).setTitle("操作失败").setMessage(
                    (exporting?"导出失败":"导入失败，请检查目标文件夹写入权限和备份格式")+"\n"+failure)
                    .setPositiveButton("关闭",null).show();
                if(!showing)shelf();
            });
        }).start();
    }
    private void addLocalBooks(ArrayList<Book> books){
        for(Uri u:LocalDocuments.list(this)){
            try{books.add(new Book(LocalDocuments.name(LocalDocuments.directory(this,u)),u));}
            catch(Exception ignored){}
        }
    }
    private void shelf() {
        showing=false;closeDocument();controls=null;
        boolean simple=prefs().getBoolean("simpleMode",true);
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);
        box.setPadding(dp(16),dp(16),dp(16),dp(12));box.setBackgroundColor(papers[theme]);setContentView(box);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);box.addView(head);
        LinearLayout titles=new LinearLayout(this);titles.setOrientation(1);
        head.addView(titles,new LinearLayout.LayoutParams(0,-2,1));
        TextView brand=serif(simple?"纸页":"纸页 · 书架",21,ink());brand.setTypeface(Typeface.SERIF,Typeface.BOLD);titles.addView(brand);
        TextView meta=label("",12,muted());titles.addView(meta);
        if(simple)meta.setVisibility(View.GONE);
        TextView menu=label("⋮",26,ink());menu.setGravity(Gravity.CENTER);menu.setContentDescription("书架菜单");
        head.addView(menu,new LinearLayout.LayoutParams(dp(44),dp(44)));
        menu.setOnClickListener(v->showShelfMenu(menu));
        String tree=prefs().getString("tree","");
        ArrayList<Book> books=new ArrayList<>();
        if(!tree.isEmpty())try{
            Uri t=Uri.parse(tree);scan(t,android.provider.DocumentsContract.getTreeDocumentId(t),books,new HashSet<>(),0);
        }catch(Exception e){message("请重新选择文件夹");}
        addLocalBooks(books);
        books.sort((a,b)->a.name.compareToIgnoreCase(b.name));
        meta.setText(books.size()+" 本 · "+(tree.isEmpty()?"未选择文件夹":"本地文件夹"));
        if(!simple)rule(box);
        renderShelfItems(box,books);
    }

    private void shelfMenuAction(int item){
        switch(item){
            case 0:newShelf();break;
            case 1:importChoice();break;
            case 2:exportChoice();break;
            case 3:choose();break;
            case 4:homeSettings();break;
            case 5:
                try{
                    startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/Cpanoe/Android-Document-Viewer")));
                }catch(ActivityNotFoundException e){message("未找到可打开网页的应用");}
                break;
        }
    }
    private void showShelfMenu(View anchor){
        anchor.setBackground(shape(line(),8,0));
        LinearLayout outer=new LinearLayout(this);outer.setOrientation(1);
        outer.setClipChildren(false);outer.setClipToPadding(false);
        View tip=new View(this){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onDraw(Canvas canvas){
                float x=getWidth()-dp(26);
                Path triangle=new Path();triangle.moveTo(x-dp(6),getHeight());
                triangle.lineTo(x,dp(1));triangle.lineTo(x+dp(6),getHeight());
                p.setColor(line());p.setStyle(Paint.Style.FILL);canvas.drawPath(triangle,p);
                triangle.reset();triangle.moveTo(x-dp(5),getHeight());
                triangle.lineTo(x,dp(2));triangle.lineTo(x+dp(5),getHeight());
                p.setColor(card());canvas.drawPath(triangle,p);
            }
        };
        outer.addView(tip,new LinearLayout.LayoutParams(-1,dp(7)));
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);
        panel.setBackground(shape(card(),12,line()));panel.setElevation(dp(8));
        panel.setPadding(dp(4),dp(6),dp(4),dp(6));outer.addView(panel,new LinearLayout.LayoutParams(-1,-2));
        android.widget.PopupWindow pop=new android.widget.PopupWindow(outer,dp(216),-2,true);
        pop.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        pop.setOutsideTouchable(true);
        pop.setOnDismissListener(()->anchor.setBackgroundColor(0));
        String[] names={"新建书架","导入书架","导出书架","选择文件夹","主页设置","关于纸页"};
        for(int i=0;i<names.length;i++){
            if(i==3 || i==5){
                View divider=new View(this);divider.setBackgroundColor(line());
                LinearLayout.LayoutParams d=new LinearLayout.LayoutParams(-1,dp(1));
                d.setMargins(dp(10),dp(4),dp(10),dp(4));panel.addView(divider,d);
            }
            final int action=i;
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12),0,dp(12),0);
            panel.addView(row,new LinearLayout.LayoutParams(-1,dp(46)));
            row.addView(new MenuIcon(i,i==0?accent():muted()),new LinearLayout.LayoutParams(dp(18),dp(18)));
            TextView text=label(names[i],14,i==0?accent():ink());
            text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            text.setPadding(dp(11),0,0,0);row.addView(text);
            row.setBackground(shape(0x00000000,8,0));
            row.setOnTouchListener((v,event)->{
                int a=event.getActionMasked();
                if(a==MotionEvent.ACTION_DOWN)v.setBackground(shape((accent() & 0x00ffffff)|0x14000000,8,0));
                if(a==MotionEvent.ACTION_UP || a==MotionEvent.ACTION_CANCEL)v.setBackground(shape(0,8,0));
                return false;
            });
            row.setOnClickListener(v->{pop.dismiss();shelfMenuAction(action);});
        }
        pop.showAsDropDown(anchor,dp(4),dp(4),Gravity.END);
        outer.setAlpha(0f);outer.setTranslationY(-dp(6));
        outer.animate().alpha(1f).translationY(0).setDuration(140)
          .setInterpolator(new android.view.animation.PathInterpolator(.2f,.8f,.25f,1f)).start();
    }
    private class MenuIcon extends View {
        final int kind,color;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        MenuIcon(int kind,int color){super(ReaderActivity.this);this.kind=kind;this.color=color;}
        void path(Canvas c,float... xy){
            Path path=new Path();path.moveTo(xy[0],xy[1]);
            for(int j=2;j<xy.length;j+=2)path.lineTo(xy[j],xy[j+1]);
            c.drawPath(path,p);
        }
        protected void onDraw(Canvas c){
            c.save();c.scale(getWidth()/24f,getHeight()/24f);
            p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            switch(kind){
                case 0:path(c,12,4,12,20);path(c,4,12,20,12);break;
                case 1:path(c,4,15,4,20,20,20,20,15);path(c,12,3,12,15,7,10);path(c,12,15,17,10);break;
                case 2:path(c,4,15,4,20,20,20,20,15);path(c,12,16,12,4,7,9);path(c,12,4,17,9);break;
                case 3:path(c,3,19,3,6,10,6,12,9,21,9,21,19,3,19);break;
                case 4:path(c,3,6,21,6);path(c,3,12,21,12);path(c,3,18,21,18);
                    for(int[] a:new int[][]{{8,6},{16,12},{10,18}}){
                        p.setStyle(Paint.Style.FILL);p.setColor(card());c.drawCircle(a[0],a[1],2.7f,p);
                        p.setStyle(Paint.Style.STROKE);p.setColor(color);c.drawCircle(a[0],a[1],2.7f,p);
                    }break;
                case 5:c.drawCircle(12,12,9,p);path(c,12,11,12,17);
                    p.setStyle(Paint.Style.FILL);c.drawCircle(12,7.5f,1,p);break;
            }
            c.restore();
        }
    }

    private static class ShelfNode {
        final String id,name; final Book book;
        ShelfNode(String id,String name,Book book){this.id=id;this.name=name;this.book=book;}
        boolean folder(){return book==null;}
    }
    private String parentOf(String id){
        if(id.startsWith("f:"))return prefs().getString("parent:"+id.substring(2),"");
        if(id.startsWith("b:"))return prefs().getString("shelf:"+id.substring(2),"");
        return "";
    }
    private ArrayList<String> orderOf(String parent){
        ArrayList<String> result=new ArrayList<>();
        try{org.json.JSONArray a=new org.json.JSONArray(prefs().getString("order:"+parent,"[]"));
            for(int i=0;i<a.length();i++)result.add(a.getString(i));}catch(Exception ignored){}
        return result;
    }
    private void saveOrder(String parent,List<String> order){
        prefs().edit().putString("order:"+parent,new org.json.JSONArray(order).toString()).apply();
    }
    private final ArrayList<ShelfNode> currentNodes=new ArrayList<>();
    private ArrayList<String> completeOrder(String group){
        ArrayList<String> stored=orderOf(group),result=new ArrayList<>();
        for(String id:stored)if(parentOf(id).equals(group) && !result.contains(id))result.add(id);
        ArrayList<ShelfNode> remaining=new ArrayList<>();
        for(ShelfNode n:currentNodes)if(parentOf(n.id).equals(group) && !result.contains(n.id))remaining.add(n);
        remaining.sort((a,b)->a.folder()!=b.folder()?(a.folder()?-1:1):a.name.compareToIgnoreCase(b.name));
        for(ShelfNode n:remaining)result.add(n.id);
        return result;
    }
    private void placeNode(String source,String target,boolean inside,boolean after){
        if(source.equals(target))return;
        String destination=inside?(target.startsWith("f:")?target.substring(2):""):parentOf(target);
        if(source.startsWith("f:")){
            String folder=source.substring(2),p=destination;
            HashSet<String> seen=new HashSet<>();
            while(!p.isEmpty() && seen.add(p)){
                if(p.equals(folder)){message("不能移入自身或子书架");return;}
                p=parentOf("f:"+p);
            }
        }
        String old=parentOf(source);
        ArrayList<String> previous=completeOrder(old);previous.remove(source);saveOrder(old,previous);
        if(source.startsWith("f:"))prefs().edit().putString("parent:"+source.substring(2),destination).apply();
        else if(source.startsWith("b:"))prefs().edit().putString("shelf:"+source.substring(2),destination).apply();
        ArrayList<String> order=completeOrder(destination);order.remove(source);
        int at=inside?-1:order.indexOf(target);
        if(at<0)order.add(source);else order.add(at+(after?1:0),source);
        saveOrder(destination,order);
        if(inside && !destination.isEmpty())prefs().edit().putBoolean("expanded:"+destination,true).apply();
        shelf();
    }
    private void attachDrag(View cell,ShelfNode node){
        cell.setTag(node.id);
        cell.setOnLongClickListener(v->{
            View target=findViewById(android.R.id.content).findViewWithTag("root-drop-target");
            if(target!=null)target.setVisibility(View.VISIBLE);
            android.content.ClipData data=android.content.ClipData.newPlainText("纸页",node.id);
            View.DragShadowBuilder shadow=new View.DragShadowBuilder(v);
            return v.startDragAndDrop(data,shadow,node.id,0);
        });
        cell.setOnDragListener((v,event)->{
            switch(event.getAction()){
                case android.view.DragEvent.ACTION_DRAG_STARTED:return event.getLocalState() instanceof String;
                case android.view.DragEvent.ACTION_DRAG_ENTERED:v.setAlpha(.65f);return true;
                case android.view.DragEvent.ACTION_DRAG_EXITED:v.setAlpha(1);return true;
                case android.view.DragEvent.ACTION_DROP:
                    v.setAlpha(1);
                    String source=(String)event.getLocalState();
                    if(source==null)return false;
                    float x=event.getX()/Math.max(1,v.getWidth());
                    boolean inside=node.folder() && x>=.25f && x<=.75f;
                    v.post(()->placeNode(source,node.id,inside,x>.5f));return true;
                case android.view.DragEvent.ACTION_DRAG_ENDED:v.setAlpha(1);return true;
                default:return true;
            }
        });
    }
    private View nodeCell(ShelfNode node,int width){
        LinearLayout cell=new LinearLayout(this);cell.setOrientation(1);
        cell.setPadding(dp(5),dp(12),dp(5),dp(8));
        if(node.folder()){
            LinearLayout face=new LinearLayout(this);face.setOrientation(1);face.setGravity(Gravity.CENTER);
            face.setBackground(shape(card(),8,line()));
            cell.addView(face,new LinearLayout.LayoutParams(-1,Math.round(width*1.33f)));
            ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.shelf_folder);icon.setColorFilter(accent());
            face.addView(icon,new LinearLayout.LayoutParams(dp(42),dp(42)));
            TextView name=serif(node.name,15,ink());name.setGravity(Gravity.CENTER);name.setMaxLines(3);face.addView(name);
            boolean expanded=prefs().getBoolean("expanded:"+node.name,false);
            TextView state=label(expanded?"收起":"展开",12,muted());state.setGravity(Gravity.CENTER);cell.addView(state);
            cell.setOnClickListener(v->toggleFolder(node.name));
        }else{
            Book b=node.book;
            FrameLayout stack=new FrameLayout(this);
            cell.addView(stack,new LinearLayout.LayoutParams(-1,Math.round(width*1.33f)));
            View back=new View(this);back.setBackground(shape(card(),5,line()));
            FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-1,-1);bp.leftMargin=dp(2);bp.topMargin=dp(3);stack.addView(back,bp);
            TextView cover=serif(b.name.replaceFirst("[.][^.]+$",""),16,ink());
            cover.setGravity(Gravity.CENTER);cover.setMaxLines(5);cover.setPadding(dp(8),dp(8),dp(8),dp(8));
            cover.setBackground(shape(card(),5,line()));cover.setTypeface(Typeface.SERIF,Typeface.BOLD);
            FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(-1,-1);fp.rightMargin=dp(2);fp.bottomMargin=dp(3);stack.addView(cover,fp);
            int progress=prefs().getInt("progress:"+b.uri,0);
            if(prefs().getBoolean("showProgress",true)){
                FrameLayout track=new FrameLayout(this);track.setBackgroundColor(line());
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(2));lp.topMargin=dp(8);cell.addView(track,lp);
                if(progress>0){
                    View fill=new View(this);fill.setBackgroundColor(accent());
                    track.addView(fill,new FrameLayout.LayoutParams(-1,-1));
                    fill.setPivotX(0);fill.setScaleX(Math.min(100,progress)/100f);
                }
                cell.addView(label(progress==0?"未读":"已读 "+progress+"%",12,muted()));
            }
            if(prefs().getBoolean("showPages",false))cell.addView(label(prefs().getInt("count:"+b.uri,0)+" 页",12,muted()));
            cell.setOnClickListener(v->{try{open(b.uri);}catch(Exception e){message("无法读取文档");}});
        }
        attachDrag(cell,node);return cell;
    }
    private LinearLayout shelfList;
    private boolean folderAnimating;
    private void refreshShelfList(){
        if(shelfList==null)return;
        shelfList.removeAllViews();
        renderGroup(shelfList,"",new ArrayList<>(currentNodes),new HashSet<>(),0);
    }
    private void toggleFolder(String name){
        if(folderAnimating)return;
        boolean open=prefs().getBoolean("expanded:"+name,false);
        View contentView=findViewById(android.R.id.content);
        View tray=contentView.findViewWithTag("tray:"+name);
        boolean animate=Build.VERSION.SDK_INT<26 || android.animation.ValueAnimator.areAnimatorsEnabled();
        if(open && tray!=null && animate && tray.getHeight()>0){
            folderAnimating=true;
            final int full=tray.getHeight();
            android.animation.ValueAnimator a=android.animation.ValueAnimator.ofInt(tray.getHeight(),0);
            a.setDuration(240);a.setInterpolator(new android.view.animation.PathInterpolator(.4f,0,.2f,1));
            a.addUpdateListener(v->{android.view.ViewGroup.LayoutParams lp=tray.getLayoutParams();
                lp.height=(Integer)v.getAnimatedValue();tray.setLayoutParams(lp);
                tray.setAlpha(Math.min(1f,2f*(Integer)v.getAnimatedValue()/full));});
            a.addListener(new android.animation.AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(android.animation.Animator animation){
                    prefs().edit().putBoolean("expanded:"+name,false).apply();
                    refreshShelfList();folderAnimating=false;
                }
            });a.start();return;
        }
        prefs().edit().putBoolean("expanded:"+name,!open).apply();refreshShelfList();
        if(open || !animate)return;
        View expanded=findViewById(android.R.id.content).findViewWithTag("tray:"+name);
        if(expanded==null)return;
        expanded.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
            @Override public boolean onPreDraw(){
                if(expanded.getViewTreeObserver().isAlive())expanded.getViewTreeObserver().removeOnPreDrawListener(this);
                int full=expanded.getHeight();if(full<=0)return true;
                folderAnimating=true;
                android.view.ViewGroup.LayoutParams lp=expanded.getLayoutParams();lp.height=0;expanded.setLayoutParams(lp);
                android.animation.ValueAnimator a=android.animation.ValueAnimator.ofInt(0,full);
                a.setDuration(260);a.setInterpolator(new android.view.animation.PathInterpolator(.2f,.8f,.25f,1));
                a.addUpdateListener(v->{android.view.ViewGroup.LayoutParams p=expanded.getLayoutParams();
                    int height=(Integer)v.getAnimatedValue();
                    p.height=height;expanded.setLayoutParams(p);
                    expanded.setAlpha(Math.min(1f,2f*height/full));});
                a.addListener(new android.animation.AnimatorListenerAdapter(){
                    @Override public void onAnimationEnd(android.animation.Animator animation){
                        android.view.ViewGroup.LayoutParams p=expanded.getLayoutParams();p.height=-2;expanded.setLayoutParams(p);
                        folderAnimating=false;
                    }
                });
                expanded.setAlpha(0f);
                expanded.post(a::start);return false;
            }
        });
    }
    private void renderGroup(LinearLayout parent,String group,List<ShelfNode> all,Set<String> seen,int depth){
        if(depth>12)return;
        ArrayList<ShelfNode> nodes=new ArrayList<>();
        for(ShelfNode node:all)if(parentOf(node.id).equals(group) && !seen.contains(node.id))nodes.add(node);
        ArrayList<String> order=orderOf(group);
        nodes.sort((a,b)->{
            int ia=order.indexOf(a.id),ib=order.indexOf(b.id);
            if(ia<0)ia=Integer.MAX_VALUE;if(ib<0)ib=Integer.MAX_VALUE;
            if(ia!=ib)return Integer.compare(ia,ib);
            if(a.folder()!=b.folder())return a.folder()?-1:1;
            return a.name.compareToIgnoreCase(b.name);
        });
        int columns=getResources().getDisplayMetrics().widthPixels>=dp(600)?4:3;
        int width=Math.max(dp(40),(getResources().getDisplayMetrics().widthPixels-dp(32))/columns-dp(12)-depth*dp(8));
        LinearLayout row=null;int col=0;
        for(ShelfNode node:nodes){
            seen.add(node.id);
            if(col==0){row=new LinearLayout(this);parent.addView(row);}
            row.addView(nodeCell(node,width),new LinearLayout.LayoutParams(0,-2,1));col=(col+1)%columns;
            if(node.folder() && prefs().getBoolean("expanded:"+node.name,false)){
                while(col!=0){row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));col=(col+1)%columns;}
                LinearLayout child=new LinearLayout(this);child.setTag("tray:"+node.name);child.setOrientation(1);child.setPadding(dp(12),0,0,0);
                child.setBackgroundColor(card());parent.addView(child);
                renderGroup(child,node.name,all,seen,depth+1);
                TextView add=label("+  新建子书架",14,accent());
                child.addView(add,new LinearLayout.LayoutParams(-1,dp(44)));
                add.setOnClickListener(v->newShelf(node.name));
                if(child.getChildCount()==0)child.addView(label("拖动文档到书架中",13,muted()));
            }
        }
        if(col!=0 && row!=null)while(col++<columns)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
    }
    private void renderShelfItems(LinearLayout box,ArrayList<Book> books){
        TextView rootTarget=label("全部文档 · 拖到这里移回主页",13,muted());
        rootTarget.setTag("root-drop-target");
        rootTarget.setGravity(Gravity.CENTER_VERTICAL);box.addView(rootTarget,new LinearLayout.LayoutParams(-1,dp(38)));
        if(prefs().getBoolean("simpleMode",true))rootTarget.setVisibility(View.GONE);
        rootTarget.setOnDragListener((v,e)->{
            if(e.getAction()==android.view.DragEvent.ACTION_DRAG_ENDED && prefs().getBoolean("simpleMode",true)){
                v.setVisibility(View.GONE);return true;
            }
            if(e.getAction()==android.view.DragEvent.ACTION_DRAG_STARTED)return e.getLocalState() instanceof String;
            if(e.getAction()==android.view.DragEvent.ACTION_DROP && e.getLocalState() instanceof String){
                String source=(String)e.getLocalState();v.post(()->placeNode(source,"",true,false));return true;
            }return true;
        });
        ScrollView scroll=new ScrollView(this);box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(this);list.setOrientation(1);scroll.addView(list);shelfList=list;
        ArrayList<ShelfNode> all=new ArrayList<>();
        for(String name:shelfNames())all.add(new ShelfNode("f:"+name,name,null));
        for(Book b:books)all.add(new ShelfNode("b:"+b.uri,b.name,b));
        currentNodes.clear();currentNodes.addAll(all);
        renderGroup(list,"",all,new HashSet<>(),0);
        if(all.isEmpty()){
            TextView empty=serif("选择文件夹，添加文档",17,muted());empty.setGravity(Gravity.CENTER);
            list.addView(empty,new LinearLayout.LayoutParams(-1,dp(120)));empty.setOnClickListener(v->choose());
        }
    }
    private void homeSettings(){
        LinearLayout body=panelBody();
        Dialog d=sheet("主页设置",body);
        Switch simple=new Switch(this);simple.setText("简洁模式");simple.setTextColor(ink());
        simple.setChecked(prefs().getBoolean("simpleMode",true));body.addView(simple);
        simple.setOnCheckedChangeListener((v,on)->prefs().edit().putBoolean("simpleMode",on).apply());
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
        String[] names={"\u65e0动画","\u7b80单滑动","覆盖翻页"};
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
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION),1);
    }
    @Override protected void onActivityResult(int r,int result,Intent data) {
        super.onActivityResult(r,result,data);
        if(r==3 && result==RESULT_OK && data!=null && data.getData()!=null){
            transfer(data.getData(),false);return;
        }
        if(r==2 && result==RESULT_OK && data!=null && data.getData()!=null){transfer(data.getData(),true);return;}
        if(r==1 && result==RESULT_OK && data!=null && data.getData()!=null) {
            Uri u=data.getData();
            try {getContentResolver().takePersistableUriPermission(u,data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION));}catch(Exception ignored){}
            prefs().edit().putString("tree",u.toString()).apply();shelf();
        }
    }
    private void open(Uri u) throws Exception {
        closeDocument(); isDocx=false; pdfReflow=false; uri=u; title="文档";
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
            if(Build.VERSION.SDK_INT>=35 && !prefs().getBoolean("originalPdf",false)){
                content=extractPdfText();
                pdfReflow=!content.trim().isEmpty();
            }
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
        index=prefs().getInt("page:"+u,0); pendingAnchor=prefs().getInt("anchor:"+u,-1);
        showing=true; root=new FrameLayout(this); page=new PageView();
        root.addView(page,new FrameLayout.LayoutParams(-1,-1)); setContentView(root);
        getWindow().getDecorView().post(() -> { if(showing && page.getWidth()>0) prepare(); });
    }

    @android.annotation.TargetApi(35)
    private String extractPdfText(){
        StringBuilder out=new StringBuilder();
        try{
            for(int i=0;i<pdf.getPageCount();i++){
                try(PdfRenderer.Page p=pdf.openPage(i)){
                    for(android.graphics.pdf.content.PdfPageTextContent t:p.getTextContents()){
                        String part=t.getText();
                        if(part!=null && !part.trim().isEmpty())out.append(part.trim()).append("\n\n");
                        if(out.length()>16000000)return "";
                    }
                }
            }
        }catch(Exception e){return "";}
        return out.toString();
    }
    private final HashMap<Integer,Bitmap> docImages=new HashMap<>();
    private final ArrayList<int[]> docHeadings=new ArrayList<>();
    private final ArrayList<int[]> docAlignments=new ArrayList<>();
    private final ArrayList<int[]> docRuns=new ArrayList<>();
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
        StringBuilder result=new StringBuilder();docHeadings.clear();docImages.clear();docAlignments.clear();docRuns.clear();
        org.xmlpull.v1.XmlPullParser p=android.util.Xml.newPullParser();
        p.setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);
        p.setInput(new ByteArrayInputStream(xml),null);
        boolean inText=false,heading=false;int para=0,table=0,cell=0,run=0,style=0;
        String align="";boolean bold=false,italic=false;
        for(int e=p.getEventType();e!=1;e=p.next()){
            String name=p.getName();
            if(e==2){
                if("tbl".equals(name)){table++;}
                else if("tr".equals(name)){cell=0;}
                else if("tc".equals(name)){if(cell++>0)result.append("  |  ");}
                else if("r".equals(name)){run=result.length();bold=false;italic=false;}
                else if("b".equals(name)){bold=true;}
                else if("i".equals(name)){italic=true;}
                else if("p".equals(name)){para=result.length();heading=false;align="";}
                else if("jc".equals(name)){String v=p.getAttributeValue(null,"val");if(v!=null)align=v;}
                else if("pStyle".equals(name)){
                    String val=p.getAttributeValue(null,"val");
                    heading=val!=null && val.toLowerCase(Locale.ROOT).matches("heading[1-9]|title|\u6807\u9898[1-9]?");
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
                else if("r".equals(name) && result.length()>run && (bold || italic)){
                    docRuns.add(new int[]{run,result.length(),(bold?1:0)|(italic?2:0)});
                } else if("tr".equals(name)){result.append('\n');}
                else if("tbl".equals(name)){table=Math.max(0,table-1);result.append('\n');}
                else if("p".equals(name)){
                    if(heading && result.length()>para)docHeadings.add(new int[]{para,result.length()});
                    if(result.length()>para && !align.isEmpty())docAlignments.add(new int[]{para,result.length(),align.equals("center")?1:align.equals("right")||align.equals("end")?2:0});
                    if(table>0)result.append(' ');else result.append("\n");
                }
            }
        }
        return result.toString();
    }
    private void prepare() {
        if(!showing || page.getWidth()==0 || page.getHeight()==0) return;
        if(!isPdf || pdfReflow) {
            int anchor=pendingAnchor;
            pendingAnchor=-1;
            if(anchor<0 && layout!=null && index<starts.size())anchor=layout.getLineStart(starts.get(index));
            TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(Typeface.SERIF); paint.setTextSize(font*getResources().getDisplayMetrics().scaledDensity);
            int width=Math.min(dp(620),page.getWidth()-dp(48));
            String prefix=(isDocx || pdfReflow)?"":title+"\n\n";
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
            for(int[] r:docRuns){
                int a=offset+r[0],b=offset+r[1];
                if(b<=text.length() && b>a)text.setSpan(new android.text.style.StyleSpan(r[2]),a,b,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            for(int[] r:docAlignments){
                int a=offset+r[0],b=offset+r[1];
                if(b<=text.length() && b>a){
                    android.text.Layout.Alignment al=r[2]==1?android.text.Layout.Alignment.ALIGN_CENTER:r[2]==2?android.text.Layout.Alignment.ALIGN_OPPOSITE:android.text.Layout.Alignment.ALIGN_NORMAL;
                    text.setSpan(new android.text.style.AlignmentSpan.Standard(al),a,b,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            int start=prefix.length();
            for(int pos=start;pos<text.length();) {
                int end=TextUtils.indexOf(text,'\n',pos);
                if(end<0)end=text.length();else end++;
                String paragraph=text.subSequence(pos,end).toString().trim();
                boolean tocLine=paragraph.matches(".*[^0-9] [0-9]{1,4}$") || paragraph.replace(" ","").equals("\u76ee\u5f55");
                if(end>pos && !tocLine)text.setSpan(new android.text.style.LeadingMarginSpan.Standard(dp(font*2),0),pos,end,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                pos=end;
            }
            if(!isDocx && !pdfReflow && !title.isEmpty())text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if(!isDocx && !pdfReflow && !title.isEmpty())text.setSpan(new android.text.style.RelativeSizeSpan(1.24f),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
            if(anchor>=0){
                int line=layout.getLineForOffset(Math.min(anchor,layout.getText().length()));
                int pg=Collections.binarySearch(starts,line);
                index=pg>=0?pg:Math.max(0,-pg-2);
            }
        }
        index=Math.max(0,Math.min(index,Math.max(0,count-1)));
        render();
    }
    private void render() {
        if(isPdf && !pdfReflow && pdf!=null && count>0) {
            if(bitmap!=null) { bitmap.recycle(); bitmap=null; }
            try(PdfRenderer.Page p=pdf.openPage(index)) {
                int w=Math.min(2048,Math.max(1,page.getWidth()));
                int h=Math.min(3072,Math.max(1,(int)((float)w*p.getHeight()/p.getWidth())));
                bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE); p.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                pdfCrop=cropWhite(bitmap);pdfZoom=1;pdfPanX=0;pdfPanY=0;
            } catch(Exception ignored) {}
        }
        if((!isPdf || pdfReflow) && layout!=null && index<starts.size())
            prefs().edit().putInt("anchor:"+uri,layout.getLineStart(starts.get(index))).apply();
        prefs().edit().putString("uri",uri.toString()).putInt("count:"+uri,count).putInt("page:"+uri,index).putInt("progress:"+uri,count==0?0:Math.round(100f*(index+1)/count)).putInt("page",index).putInt("theme",theme).putInt("font",font).apply();
        page.invalidate(); updateStatus();
    }
    private void move(int delta){
        int next=index+delta;
        if(next<0 || next>=count)return;
        if(effect==2){page.beginSlide(delta);page.finishCurl(true);return;}
        index=next;render();
        if(effect==1){
            page.setTranslationX(delta>0?page.getWidth():-page.getWidth());
            page.animate().translationX(0).setDuration(280)
              .setInterpolator(new android.view.animation.PathInterpolator(.3f,.7f,.4f,1)).start();
        }
    }
    private Rect pdfCrop;
    private float pdfZoom=1f,pdfPanX=0,pdfPanY=0;
    private Rect cropWhite(Bitmap b){
        int w=b.getWidth(),h=b.getHeight(),left=w,top=h,right=0,bottom=0;
        int step=Math.max(1,Math.min(w,h)/500);
        for(int y=0;y<h;y+=step)for(int x=0;x<w;x+=step){
            int c=b.getPixel(x,y);
            if(Color.red(c)<235 || Color.green(c)<235 || Color.blue(c)<235){
                left=Math.min(left,x);right=Math.max(right,x);
                top=Math.min(top,y);bottom=Math.max(bottom,y);
            }
        }
        if(left>=right || top>=bottom)return new Rect(0,0,w,h);
        int pad=Math.max(step*2,w/50);
        return new Rect(Math.max(0,left-pad),Math.max(0,top-pad),Math.min(w,right+pad),Math.min(h,bottom+pad));
    }
    private class CurlView extends View {
        final Bitmap image,under;final int direction;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        float progress;
        CurlView(Bitmap image,Bitmap under,int direction){super(ReaderActivity.this);this.image=image;this.under=under;this.direction=direction;setWillNotDraw(false);}
        void progress(float p){progress=Math.max(0,Math.min(1,p));invalidate();}
        @Override protected void onDraw(Canvas c){
            if(under!=null)c.drawBitmap(under,0,0,paint);
            float x=direction>0?getWidth()*(1-progress):getWidth()*progress;
            int save=c.save();c.translate(x,0);
            float shadow=dp(28);
            paint.setShader(new LinearGradient(-shadow,0,0,0,0x001e170f,0x381e170f,Shader.TileMode.CLAMP));
            c.drawRect(-shadow,0,0,getHeight(),paint);paint.setShader(null);
            paint.setColor(Color.WHITE);c.drawBitmap(image,0,0,paint);c.restoreToCount(save);
        }
    }
    private class PageView extends View {
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        float downX,downY,lastX,lastY;
        boolean scaled;
        CurlView curl;
        int curlStart,curlDirection;
        boolean settling;
        android.view.VelocityTracker velocity;
        void beginSlide(int direction){
            if(curl!=null || settling || index+direction<0 || index+direction>=count)return;
            curlStart=index;curlDirection=direction;
            Bitmap snap,under=null;
            try{
                snap=Bitmap.createBitmap(getWidth(),getHeight(),Bitmap.Config.ARGB_8888);
                if(direction<0)draw(new Canvas(snap));
                else {under=Bitmap.createBitmap(getWidth(),getHeight(),Bitmap.Config.ARGB_8888);draw(new Canvas(under));}
                index+=direction;render();
                if(direction>0)draw(new Canvas(snap));
            }catch(OutOfMemoryError e){return;}
            curl=new CurlView(snap,under,direction);
            root.addView(curl,new FrameLayout.LayoutParams(-1,-1));
        }
        void dragCurl(float dx){
            if(curl==null)beginSlide(dx<0?1:-1);
            if(curl!=null)curl.progress(-dx*curlDirection/getWidth());
        }
        void finishCurl(boolean commit){
            if(curl==null || settling)return;
            settling=true;CurlView view=curl;FrameLayout host=root;
            float from=view.progress,to=commit?1:0;
            android.animation.ValueAnimator anim=android.animation.ValueAnimator.ofFloat(from,to);
            anim.setDuration(Math.max(120,(long)(280*Math.abs(to-from))));
            anim.setInterpolator(new android.view.animation.PathInterpolator(.3f,.7f,.4f,1));
            anim.addUpdateListener(v->view.progress((Float)v.getAnimatedValue()));
            anim.addListener(new android.animation.AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(android.animation.Animator a){
                    host.removeView(view);
                    if(!commit && showing){index=curlStart;render();}
                    view.image.recycle();if(view.under!=null)view.under.recycle();curl=null;settling=false;
                }
            });anim.start();
        }
        final android.view.ScaleGestureDetector scaleDetector=new android.view.ScaleGestureDetector(ReaderActivity.this,
          new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(android.view.ScaleGestureDetector d){
                if(!isPdf || pdfReflow)return false;
                scaled=true;pdfZoom=Math.max(1f,Math.min(5f,pdfZoom*d.getScaleFactor()));invalidate();return true;
            }
          });
        PageView(){super(ReaderActivity.this); setContentDescription("阅读页面，点击显示阅读设置");}
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
            super.onSizeChanged(w,h,oldw,oldh); if(showing) post(() -> prepare());
        }
        @Override protected void onDraw(Canvas c) {
            c.drawColor(papers[theme]);
            if(isPdf && !pdfReflow && bitmap!=null) {
                Rect src=pdfCrop!=null?pdfCrop:new Rect(0,0,bitmap.getWidth(),bitmap.getHeight());
                float fitW=(getWidth()-dp(16))/(float)src.width();
                float fitH=(getHeight()-dp(64))/(float)src.height();
                float scale=(getWidth()>getHeight()?fitW:Math.min(fitW,fitH))*pdfZoom;
                float w=src.width()*scale,h=src.height()*scale;
                float cx=getWidth()/2f,cy=(getHeight()-dp(32))/2f;
                float maxX=Math.max(0,(w-getWidth())/2),maxY=Math.max(0,(h-(getHeight()-dp(32)))/2);
                pdfPanX=Math.max(-maxX,Math.min(maxX,pdfPanX));
                pdfPanY=Math.max(-maxY,Math.min(maxY,pdfPanY));
                float x=cx-w/2+pdfPanX,y=cy-h/2+pdfPanY;
                p.setColor(Color.WHITE); c.drawBitmap(bitmap,src,new RectF(x,y,x+w,y+h),p);
            } else if(layout!=null && index<starts.size()) {
                int line=starts.get(index), y=layout.getLineTop(line);
                int end=index+1<starts.size()?layout.getLineTop(starts.get(index+1)):layout.getHeight();
                int save=c.save();
                float x=(getWidth()-layout.getWidth())/2f;
                c.clipRect(x,dp(36),x+layout.getWidth(),dp(36)+end-y);
                c.translate(x,dp(36)-y); layout.getPaint().setColor(ink()); layout.draw(c); c.restoreToCount(save);
            }
            if(!prefs().getBoolean("showReaderPage",true) || (controls!=null && controls.getParent()==root))return;
            p.setColor(muted()); p.setTextSize(dp(12)); p.setTypeface(Typeface.SANS_SERIF);
            String s=(index+1)+" / "+Math.max(1,count);
            int alignment=prefs().getInt("readerPageAlign",1);
            float x=alignment==0?dp(26):alignment==2?getWidth()-dp(26)-p.measureText(s):(getWidth()-p.measureText(s))/2;
            c.drawText(s,x,getHeight()-dp(16),p);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if(isPdf && !pdfReflow)scaleDetector.onTouchEvent(e);
            if(settling)return true;
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){downX=lastX=e.getX();downY=lastY=e.getY();scaled=false;
                if(velocity!=null)velocity.recycle();velocity=android.view.VelocityTracker.obtain();velocity.addMovement(e);return true;}
            if(velocity!=null)velocity.addMovement(e);
            if(isPdf && !pdfReflow && e.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN){scaled=true;return true;}
            if(isPdf && !pdfReflow && e.getActionMasked()==MotionEvent.ACTION_MOVE && !scaled &&
               (pdfZoom>1 || getWidth()>getHeight())){
                pdfPanX+=e.getX()-lastX;pdfPanY+=e.getY()-lastY;
                lastX=e.getX();lastY=e.getY();invalidate();return true;
            }
            if(effect==2 && !(isPdf && !pdfReflow && (pdfZoom>1 || getWidth()>getHeight()))){
                float dx=e.getX()-downX;
                if(e.getActionMasked()==MotionEvent.ACTION_MOVE && !scaled && Math.abs(dx)>dp(12) && Math.abs(dx)>Math.abs(e.getY()-downY)){
                    dragCurl(dx);return true;
                }
                if(curl!=null && (e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL)){
                    float speed=0;
                    if(velocity!=null){velocity.computeCurrentVelocity(1000);speed=velocity.getXVelocity()*-curlDirection;}
                    finishCurl(e.getActionMasked()!=MotionEvent.ACTION_CANCEL && (curl.progress>=.3f || speed>=dp(400)));
                    if(velocity!=null){velocity.recycle();velocity=null;}return true;
                }
            }
            if(e.getActionMasked()==MotionEvent.ACTION_UP){
                if(isPdf && !pdfReflow && (scaled || pdfZoom>1 || (getWidth()>getHeight() && (Math.abs(e.getX()-downX)>dp(15) || Math.abs(e.getY()-downY)>dp(15)))))return true;
                float dx=e.getX()-downX,dy=e.getY()-downY;
                if(Math.abs(dx)>dp(40) && Math.abs(dx)>Math.abs(dy)) {if(effect!=2)move(dx<0?1:-1);}
                else if(Math.abs(dx)<dp(15)&&Math.abs(dy)<dp(15)) {
                    float fraction=e.getX()/getWidth();
                    if(fraction<1f/3f)move(-1);else if(fraction>2f/3f)move(1);else toggle();
                }
                if(velocity!=null){velocity.recycle();velocity=null;}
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
        ArrayList<int[]> items=new ArrayList<>();
        if(layout!=null && (!isPdf || pdfReflow)){
            int prefix=(isDocx || pdfReflow)?0:title.length()+2;
            for(int[] h:docHeadings)items.add(new int[]{h[0]+prefix,h[1]+prefix});
            if(items.isEmpty()){
                String raw=layout.getText().toString();
                Matcher m=Pattern.compile("(?m)^\\s*(第[一二三四五六七八九十百0-9]+[章节卷部][^\\n]{0,60}|Chapter [0-9]+[^\\n]{0,60})").matcher(raw);
                while(m.find() && items.size()<1000)items.add(new int[]{m.start(1),m.end(1)});
            }
        }
        int current=0;
        for(int i=0;i<items.size();i++){
            int[] h=items.get(i);int line=layout.getLineForOffset(h[0]);
            int pg=Collections.binarySearch(starts,line);if(pg<0)pg=Math.max(0,-pg-2);
            if(pg<=index)current=i;
        }
        int size=items.isEmpty()?count:items.size();
        for(int i=0;i<size;i++){
            int pg=i;String snippet="\u7b2c "+(i+1)+" \u9875";
            if(!items.isEmpty()){
                int[] h=items.get(i);int line=layout.getLineForOffset(h[0]);
                pg=Collections.binarySearch(starts,line);if(pg<0)pg=Math.max(0,-pg-2);
                snippet=layout.getText().subSequence(h[0],Math.min(h[1],layout.getText().length())).toString().trim();
            }
            final int target=pg;boolean selected=items.isEmpty()?pg==index:i==current;
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
            if(selected)row.setBackgroundColor(theme==3?0xff322521:0xfff2e4d7);
            row.setPadding(dp(8),0,dp(8),0);body.addView(row,new LinearLayout.LayoutParams(-1,dp(48)));
            TextView num=label(String.format(Locale.ROOT,"%02d",i+1),13,selected?accent():muted());
            row.addView(num,new LinearLayout.LayoutParams(dp(34),-1));
            TextView name=serif(snippet,15,selected?accent():ink());name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(name,new LinearLayout.LayoutParams(0,-1,1));
            row.addView(label(" "+(pg+1),13,muted()));
            row.setOnClickListener(v->{index=target;render();if(ref[0]!=null)ref[0].dismiss();hideChrome();});rule(body);
        }
        ref[0]=sheet("\u76ee\u5f55",body);
    }
    private void settings(){
        LinearLayout body=panelBody();
        LinearLayout numberBox=panelBody();body.addView(numberBox);
        Switch showNumber=new Switch(this);showNumber.setText("阅读页底部页码");showNumber.setTextColor(ink());
        showNumber.setChecked(prefs().getBoolean("showReaderPage",true));numberBox.addView(showNumber,new LinearLayout.LayoutParams(-1,dp(48)));
        TextView sample=label("1 / 10",13,muted());sample.setBackground(shape(card(),8,line()));sample.setPadding(dp(12),0,dp(12),0);
        LinearLayout choices=new LinearLayout(this);numberBox.addView(choices);
        TextView[] options=new TextView[3];
        Runnable refresh=()->{
            int selected=prefs().getInt("readerPageAlign",1);
            sample.setVisibility(showNumber.isChecked()?View.VISIBLE:View.GONE);
            sample.setGravity((selected==0?Gravity.START:selected==2?Gravity.END:Gravity.CENTER_HORIZONTAL)|Gravity.CENTER_VERTICAL);
            for(int j=0;j<3;j++){
                options[j].setBackground(shape(selected==j?card():papers[theme],8,selected==j?accent():line()));
                options[j].setTextColor(selected==j?accent():muted());
                options[j].setEnabled(showNumber.isChecked());
            }
            if(page!=null)page.invalidate();
        };
        String[] labels={"居左","居中","居右"};
        for(int i=0;i<3;i++){
            final int align=i;TextView option=label(labels[i],15,ink());options[i]=option;option.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44),1);lp.setMargins(dp(2),dp(6),dp(2),dp(6));choices.addView(option,lp);
            option.setOnClickListener(v->{prefs().edit().putInt("readerPageAlign",align).apply();refresh.run();});
        }
        numberBox.addView(sample,new LinearLayout.LayoutParams(-1,dp(38)));
        showNumber.setOnCheckedChangeListener((v,on)->{prefs().edit().putBoolean("showReaderPage",on).apply();refresh.run();});
        refresh.run();
        TextView size=label("字号  "+font+" sp",16,ink());body.addView(size);
        SeekBar bar=new SeekBar(this);bar.setMax(9);bar.setProgress(Math.max(0,Math.min(9,font-15)));bar.setEnabled(!isPdf || pdfReflow);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));bar.setThumbTintList(android.content.res.ColorStateList.valueOf(accent()));body.addView(bar);
        TextView preview=serif("人应该怎样度过一生\n把时间花在值得的人和事上。",font,ink());
        preview.setPadding(dp(16),dp(12),dp(16),dp(12));preview.setBackground(shape(card(),8,line()));body.addView(preview);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int v,boolean user){if(user){font=15+v;size.setText("字号  "+font+" sp");preview.setTextSize(font);prefs().edit().putInt("font",font).apply();}}
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){if(!isPdf || pdfReflow)prepare();}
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
        Dialog[] pdfSheet=new Dialog[1];
        if(isPdf){
            TextView hint=label(pdfReflow?"PDF · 文字重排":"PDF · 原始页面",16,ink());body.addView(hint);
            TextView mode=label("切换 PDF 阅读模式",16,accent());
            body.addView(mode,new LinearLayout.LayoutParams(-1,dp(48)));
            mode.setOnClickListener(v->{
                boolean original=pdfReflow;
                if(!original && Build.VERSION.SDK_INT>=35){
                    if(content.isEmpty())content=extractPdfText();
                    if(content.trim().isEmpty()){message("该 PDF 没有可提取的文字");return;}
                }else if(!original)return;
                pdfReflow=!original; prefs().edit().putBoolean("originalPdf",original).apply();
                index=0;if(pdfSheet[0]!=null)pdfSheet[0].dismiss();hideChrome();prepare();
                if(!pdfReflow)render();
                if(pdfReflow)message("文字重排");else message("原始页面");
            });
        }
        Dialog d=sheet("阅读设置",body);pdfSheet[0]=d;
        colors.setOnCheckedChangeListener((g,id)->{theme=id-500;prefs().edit().putInt("theme",theme).apply();d.dismiss();hideChrome();prepare();});
        d.setOnDismissListener(x->{hideChrome();if(showing)prepare();});
    }
    private void message(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void closeDocument(){
        if(pdf!=null){pdf.close();pdf=null;} if(descriptor!=null){try{descriptor.close();}catch(Exception ignored){} descriptor=null;}
        if(bitmap!=null){bitmap.recycle();bitmap=null;} layout=null;content="";starts.clear();docImages.clear();docHeadings.clear();docAlignments.clear();docRuns.clear();
    }
    @Override public void onBackPressed(){
        if(showing && controls!=null && controls.getParent()==root){hideChrome();return;}
        if(showing){shelf();return;} super.onBackPressed();
    }
    @Override protected void onDestroy(){closeDocument();super.onDestroy();}
}
