
package cn.zhiye.reader;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

public class LocalDocuments extends ContentProvider {
    static File base(Context c){return new File(c.getFilesDir(),"imported");}
    static Uri uri(String id){return new Uri.Builder().scheme("content").authority("cn.zhiye.reader.local").appendPath(id).build();}
    static Uri create(Context c,String name) throws IOException {
        String id=UUID.randomUUID().toString();
        File dir=new File(base(c),id);
        if(!dir.mkdirs())throw new IOException("Cannot create local directory");
        File f=new File(dir,"document");
        if(!f.createNewFile())throw new IOException("Cannot create local file");
        try(FileOutputStream out=new FileOutputStream(new File(dir,"name"))){out.write(name.getBytes("UTF-8"));}
        return uri(id);
    }
    static File directory(Context c,Uri u) throws FileNotFoundException {
        String id=u.getLastPathSegment();
        if(id==null || !id.matches("[0-9a-fA-F-]{36}"))throw new FileNotFoundException();
        return new File(base(c),id);
    }
    static String name(File dir) throws IOException {
        try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(new File(dir,"name")),"UTF-8"))){return in.readLine();}
    }
    static ArrayList<Uri> list(Context c){
        ArrayList<Uri> result=new ArrayList<>();File[] dirs=base(c).listFiles();
        if(dirs!=null)for(File d:dirs)if(new File(d,"document").isFile() && new File(d,"name").isFile())result.add(uri(d.getName()));
        return result;
    }
    @Override public boolean onCreate(){return true;}
    @Override public Cursor query(Uri u,String[] projection,String selection,String[] args,String sort){
        String[] cols=projection!=null?projection:new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor cursor=new MatrixCursor(cols);
        try{
            File dir=directory(getContext(),u);Object[] row=new Object[cols.length];
            for(int i=0;i<cols.length;i++){
                if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]=name(dir);
                else if(OpenableColumns.SIZE.equals(cols[i]))row[i]=new File(dir,"document").length();
            }
            cursor.addRow(row);
        }catch(IOException ignored){}
        return cursor;
    }
    @Override public String getType(Uri u){
        try{
            String n=name(directory(getContext(),u)).toLowerCase(Locale.ROOT);
            if(n.endsWith(".pdf"))return "application/pdf";
            if(n.endsWith(".docx"))return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }catch(IOException ignored){}
        return "text/plain";
    }
    @Override public ParcelFileDescriptor openFile(Uri u,String mode) throws FileNotFoundException {
        File f=new File(directory(getContext(),u),"document");
        return ParcelFileDescriptor.open(f,mode.equals("w")?ParcelFileDescriptor.MODE_WRITE_ONLY|ParcelFileDescriptor.MODE_TRUNCATE:ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
