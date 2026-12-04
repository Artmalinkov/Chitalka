package ru.devimind.chitalka.checks;

import android.app.*;
import android.os.Bundle;
import ru.devimind.chitalka.*;
import org.json.*;
import java.io.*;

/** Uses only the old public API so the fixture can be created before updating SQLite 6. */
public final class QuoteLegacySeed extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static Library.Note note(Library library,String book,String type,String title,String body,int source,String parent,String structural){Library.Note n=library.add(book,type,source,body);n.title=title;n.parent=parent;n.structureType=structural;library.save(n);return n;}
    static JSONObject create(Library library,File folder)throws Exception{
        folder.mkdirs();String book=library.addPaper();Library.BookRow row=library.book(book);row.title="Привязки цитат — проверка обновления";library.saveBook(row);library.paperProgress(book,25,240);
        Library.Note section=note(library,book,"section","I. Начало","Сохранённый раздел",-1,null,"Раздел"),a=note(library,book,"hero","Анна","Описание Анны",-1,null,""),b=note(library,book,"hero","Борис","Описание Бориса",-1,null,"");
        Library.Note first=note(library,book,"quote","Цитата до обновления","Любовь меняет человека.\nВторая строка цитаты.",25,section.id,""),second=note(library,book,"quote","Вторая цитата","Слова о жизни и любви.",25,section.id,"");
        Library.HeroRelation relation=library.connectHeroes(a.id,b.id,"Друзья до обновления");JSONObject result=new JSONObject().put("book",book).put("section",section.id).put("heroA",a.id).put("heroB",b.id).put("quote",first.id).put("secondQuote",second.id).put("relation",relation.id);
        try(Writer out=new OutputStreamWriter(new FileOutputStream(new File(folder,"legacy.json")),"UTF-8")){out.write(result.toString(2));}return result;
    }
    @Override public void onStart(){Bundle result=new Bundle();try{Library library=new Library(getTargetContext());if(library.getReadableDatabase().getVersion()!=6)throw new AssertionError("Seed requires the previous SQLite 6 app");JSONObject data=create(library,new File(getTargetContext().getFilesDir(),"quote-links-1.1.0"));result.putString("result","PASS: legacy book, 5 notes and a hero relation created");result.putString("book",data.getString("book"));finish(Activity.RESULT_OK,result);}catch(Throwable error){result.putString("result","FAIL: "+error);finish(Activity.RESULT_CANCELED,result);}}
}
