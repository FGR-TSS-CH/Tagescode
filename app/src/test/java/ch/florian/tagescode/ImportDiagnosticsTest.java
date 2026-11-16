package ch.florian.tagescode;
import org.junit.Test;
import static org.junit.Assert.*;
public class ImportDiagnosticsTest {
 @Test public void detectsWrappedPermissionFailureWithoutLeakingMessage(){String text=ImportDiagnostics.describe("Öffnen",new java.io.IOException("secret-uri",new SecurityException("secret-code")));assertTrue(text.contains("Zugriff verweigert"));assertTrue(text.contains("SecurityException"));assertFalse(text.contains("secret"));}
 @Test public void missingFileIsNotAssumedDeleted(){assertTrue(ImportDiagnostics.describe("Lesen",new java.io.FileNotFoundException()).contains("beweist nicht"));}
}
