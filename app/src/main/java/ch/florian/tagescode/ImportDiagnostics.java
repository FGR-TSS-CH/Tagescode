package ch.florian.tagescode;

/** Deliberately excludes exception messages, URIs and file contents. */
final class ImportDiagnostics {
    static String describe(String phase, Throwable error) {
        StringBuilder types=new StringBuilder();
        boolean denied=false,missing=false,noStream=false;
        Throwable current=error;
        for(int depth=0;current!=null && depth<6;depth++) {
            if(depth>0)types.append(" → ");
            types.append(current.getClass().getSimpleName());
            denied |= current instanceof SecurityException;
            missing |= current instanceof java.io.FileNotFoundException;
            noStream |= current instanceof CloudCodeFileAccess.ProviderStreamUnavailableException;
            if(current.getCause()==current)break;
            current=current.getCause();
        }
        String hint=denied?"Zugriff verweigert. Berechtigung oder Anmeldung prüfen.":
            missing?"Datei oder Dateianbieter nicht verfügbar. Dies beweist nicht, dass die Datei gelöscht wurde.":
            noStream?"Der Dateianbieter hat keinen Datenstrom geliefert.":
            "Technischer Zugriff-/Importfehler; Ursache noch nicht eindeutig.";
        return "Schritt: "+phase+"\n"+hint+"\nFehlertyp: "+types;
    }
}
