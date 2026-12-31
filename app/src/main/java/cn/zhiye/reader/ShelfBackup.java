
package cn.zhiye.reader;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

final class ShelfBackup {
    final Activity activity;
    final SharedPreferences prefs;
    ShelfBackup(Activity a,SharedPreferences p){activity=a;prefs=p;}
    void exportTo(Uri target,Map<Uri,String> books,boolean progress) throws Exception {
        JSONObject meta=new JSONObject();
        meta.put("version",1);meta.put("shelves",new JSONArray(prefs.getString("shelves","[]")));
        JSONArray list=new JSONArray();int n=0;
        for(Map.Entry<Uri,String> entry:books.entrySet()){
            Uri u=entry.getKey();JSONObject book=new JSONObject();
            book.put("file","books/"+n++);book.put("name",entry.getValue());
            book.put("shelf",prefs.getString("shelf:"+u,""));
            if(progress){
                book.put("page",prefs.getInt("page:"+u,0));
                book.put("anchor",prefs.getInt("anchor:"+u,-1));
                book.put("progress",prefs.getInt("progress:"+u,0));
                book.put("count",prefs.getInt("count:"+u,0));
            }
            list.put(book);
        }
        meta.put("books",list);meta.put("progress",progress);
        JSONObject parents=new JSONObject(),orders=new JSONObject();
        HashMap<String,String> ids=new HashMap<>();
        int number=0;
        for(Uri u:books.keySet())ids.put("b:"+u,"b:books/"+number++);
        JSONArray folders=new JSONArray(prefs.getString("shelves","[]"));
        for(int i=0;i<folders.length();i++){
            String name=folders.getString(i);
            parents.put(name,prefs.getString("parent:"+name,""));
        }
        for(Map.Entry<String,?> item:prefs.getAll().entrySet()){
            if(!item.getKey().startsWith("order:"))continue;
            JSONArray old=new JSONArray((String)item.getValue()), next=new JSONArray();
            for(int i=0;i<old.length();i++){
                String id=old.getString(i);
                if(id.startsWith("f:"))next.put(id);
                else if(ids.containsKey(id))next.put(ids.get(id));
            }
            orders.put(item.getKey().substring(6),next);
        }
        meta.put("parents",parents);meta.put("orders",orders);
        try(ZipOutputStream zip=new ZipOutputStream(activity.getContentResolver().openOutputStream(target,"wt"))){
            zip.putNextEntry(new ZipEntry("manifest.json"));zip.write(meta.toString().getBytes("UTF-8"));zip.closeEntry();
            byte[] buf=new byte[8192];
            for(int i=0;i<list.length();i++){
                JSONObject b=list.getJSONObject(i);
                Uri source=new ArrayList<>(books.keySet()).get(i);
                try(InputStream in=activity.getContentResolver().openInputStream(source)){
                    if(in==null)throw new IOException("Cannot read document");
                    zip.putNextEntry(new ZipEntry(b.getString("file")));
                    int len;while((len=in.read(buf))!=-1)zip.write(buf,0,len);
                    zip.closeEntry();
                }
            }
        }
    }
    private ZipInputStream openZip(Uri source) throws IOException {
        InputStream in=activity.getContentResolver().openInputStream(source);
        if(in==null)throw new IOException("无法读取所选文件");
        return new ZipInputStream(in);
    }
    void importFrom(Uri source,Uri tree) throws Exception {
        JSONObject manifest=null;
        try(ZipInputStream zip=openZip(source)){
            ZipEntry entry;byte[] buf=new byte[8192];
            while((entry=zip.getNextEntry())!=null){
                if(!entry.getName().equals("manifest.json"))continue;
                ByteArrayOutputStream json=new ByteArrayOutputStream();int n;
                while((n=zip.read(buf))!=-1){
                    if(json.size()+n>4000000)throw new IOException("备份目录过大");
                    json.write(buf,0,n);
                }
                try{
                    JSONObject candidate=new JSONObject(json.toString("UTF-8"));
                    if(candidate.has("version") && candidate.has("books") && candidate.has("shelves")){
                        manifest=candidate;break;
                    }
                }catch(JSONException ignored){}
            }
        }
        if(manifest==null){importDocuments(source);return;}
        restoreBackup(source,manifest);
    }
    private void importDocuments(Uri source) throws Exception {
        int imported=0;
        LinkedHashSet<String> shelves=new LinkedHashSet<>();
        JSONArray existing=new JSONArray(prefs.getString("shelves","[]"));
        for(int i=0;i<existing.length();i++)shelves.add(existing.getString(i));
        SharedPreferences.Editor edit=prefs.edit();
        try(ZipInputStream zip=openZip(source)){
            ZipEntry entry;byte[] buf=new byte[8192];
            while((entry=zip.getNextEntry())!=null){
                if(entry.isDirectory())continue;
                String[] parts=entry.getName().replace('\\','/').split("/");
                String name=parts[parts.length-1];
                if(!name.toLowerCase(Locale.ROOT).matches(".*[.](txt|pdf|docx)$"))continue;
                // A DOCX is itself a ZIP. Its internal XML files are not documents to import.
                Uri dest=LocalDocuments.create(activity,name);
                try(OutputStream out=activity.getContentResolver().openOutputStream(dest)){
                    if(out==null)throw new IOException("无法写入文档");
                    int n;long size=0;
                    while((n=zip.read(buf))!=-1){
                        size+=n;if(size>128000000)throw new IOException("文档过大");
                        out.write(buf,0,n);
                    }
                }
                String parent="";
                for(int i=0;i<parts.length-1;i++){
                    String folder=parts[i].trim();
                    if(folder.isEmpty() || folder.equals(".") || folder.equals(".."))continue;
                    if(!shelves.contains(folder)){
                        shelves.add(folder);edit.putString("parent:"+folder,parent);
                    }
                    parent=folder;
                }
                edit.putString("shelf:"+dest,parent);imported++;
            }
        }
        if(imported==0)throw new IOException("压缩包中没有可导入的 TXT、PDF 或 DOCX 文档");
        edit.putString("shelves",new JSONArray(shelves).toString()).apply();
    }
    private void restoreBackup(Uri source,JSONObject meta) throws Exception {
        HashMap<String,String> restored=new HashMap<>();
        HashSet<String> completed=new HashSet<>();
        try(ZipInputStream zip=openZip(source)){
            ZipEntry entry;byte[] buf=new byte[8192];int n;
            if(meta.optInt("version")!=1)throw new IOException("Unsupported backup");
            JSONArray books=meta.getJSONArray("books");
            HashMap<String,JSONObject> entries=new HashMap<>();
            for(int i=0;i<books.length();i++){JSONObject b=books.getJSONObject(i);entries.put(b.getString("file"),b);}
            
            while((entry=zip.getNextEntry())!=null){
                JSONObject b=entries.get(entry.getName());if(b==null || completed.contains(entry.getName()))continue;
                String name=b.getString("name").replace('/','_').replace('\\','_');
                String lower=name.toLowerCase(Locale.ROOT);
                String mime=lower.endsWith(".pdf")?"application/pdf":lower.endsWith(".docx")?"application/vnd.openxmlformats-officedocument.wordprocessingml.document":"text/plain";
                Uri dest=LocalDocuments.create(activity,name);
                if(dest==null)throw new IOException("Cannot create document");
                restored.put("b:"+entry.getName(),"b:"+dest);
                try(OutputStream out=activity.getContentResolver().openOutputStream(dest)){
                    long size=0;
                    while((n=zip.read(buf))!=-1){size+=n;if(size>128000000)throw new IOException("Document too large");out.write(buf,0,n);}
                }
                completed.add(entry.getName());
                SharedPreferences.Editor edit=prefs.edit().putString("shelf:"+dest,b.optString("shelf",""));
                if(meta.optBoolean("progress"))edit.putInt("page:"+dest,b.optInt("page",0))
                    .putInt("anchor:"+dest,b.optInt("anchor",-1)).putInt("progress:"+dest,b.optInt("progress",0))
                    .putInt("count:"+dest,b.optInt("count",0));
                edit.apply();
            }
        }
        if(meta!=null && completed.size()!=meta.getJSONArray("books").length())
            throw new IOException("Backup is incomplete; some documents are missing");
        if(meta!=null){
            LinkedHashSet<String> names=new LinkedHashSet<>();
            JSONArray existing=new JSONArray(prefs.getString("shelves","[]")),incoming=meta.getJSONArray("shelves");
            for(int i=0;i<existing.length();i++)names.add(existing.getString(i));
            for(int i=0;i<incoming.length();i++)names.add(incoming.getString(i));
            SharedPreferences.Editor edit=prefs.edit().putString("shelves",new JSONArray(names).toString());
            JSONObject parents=meta.optJSONObject("parents"),orders=meta.optJSONObject("orders");
            if(parents!=null){
                Iterator<String> keys=parents.keys();
                while(keys.hasNext()){String name=keys.next();edit.putString("parent:"+name,parents.optString(name,""));}
            }
            if(orders!=null){
                Iterator<String> keys=orders.keys();
                while(keys.hasNext()){
                    String group=keys.next();JSONArray incomingOrder=orders.getJSONArray(group);
                    JSONArray merged=new JSONArray(prefs.getString("order:"+group,"[]"));
                    for(int i=0;i<incomingOrder.length();i++){
                        String id=incomingOrder.getString(i),mapped=id.startsWith("f:")?id:restored.get(id);
                        if(mapped!=null){boolean found=false;for(int j=0;j<merged.length();j++)if(mapped.equals(merged.optString(j)))found=true;
                            if(!found)merged.put(mapped);}
                    }
                    edit.putString("order:"+group,merged.toString());
                }
            }
            edit.apply();
        }
    }
}
