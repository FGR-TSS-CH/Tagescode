package ch.florian.tagescode;

import android.content.Context;
import java.time.ZonedDateTime;

/** Bounded, private history. Only caller-supplied safe diagnostic fields are recorded. */
final class DiagnosticLog {
    static final int EXPORT_REQUEST=2010;
    static synchronized void record(Context context,String event) {
        android.content.SharedPreferences p=context.getSharedPreferences("diagnostic_log",0);
        String old=p.getString("events","");
        String entry=ZonedDateTime.now().toString()+" | "+event.replace('\n',' ') +"\n";
        p.edit().putString("events",trim(old+entry)).apply();
    }
    static String trim(String text){
        String[] lines=text.split("\n");
        StringBuilder out=new StringBuilder();
        for(int i=Math.max(0,lines.length-150);i<lines.length;i++)out.append(lines[i]).append('\n');
        return out.toString();
    }
    private static String stamp(long time){return time==0?"Nicht erfasst":java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toString();}
    static synchronized String report(Context c){
        android.content.SharedPreferences p=c.getSharedPreferences("code_import_status",0);
        return "Tagescode - Diagnoseprotokoll\nApp-Version: "+BuildConfig.VERSION_NAME
            +"\nExport: "+ZonedDateTime.now()+"\nAndroid: "+android.os.Build.VERSION.RELEASE
            +"\nGerät: "+android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL
            +"\nAktueller Dateizugriff: "+CloudCodeFileAccess.permissionDiagnostic(c)
            +"\nLetzte Prüfung: "+stamp(p.getLong("last_attempt",0))
            +"\nLetzte erfolgreiche Prüfung: "+stamp(p.getLong("last_success",0))
            +"\nLetzter Import neuer Codes: "+stamp(p.getLong("last_new_codes",0))
            +"\nLetzter protokollierter Fehler: "+stamp(p.getLong("diagnostic_time",0))
            +"\n"+p.getString("diagnostic_detail","Kein Fehler erfasst")
            +"\nBerechtigung beim Fehler: "+p.getString("diagnostic_permission","Nicht erfasst")
            +"\nDauer bis zum Fehler: "+p.getLong("diagnostic_duration",0)+" ms"
            +"\n\nVerlauf (maximal 150 Ereignisse, ab Version 1.6.9):\n"
            +c.getSharedPreferences("diagnostic_log",0).getString("events","");
    }
}
