package android.service.quicksettings;
/** For the compiler alone: the SDK 23 has no tiles. The phone brings the real class. */
public class TileService extends android.app.Service {
    public android.os.IBinder onBind(android.content.Intent i) { return null; }
    public void onClick() { }
    public final void startActivityAndCollapse(android.content.Intent i) { }
}
