package io.github.azazel5200.autobora.diagnostic;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.widget.*;

public final class MainActivity extends Activity {
    private static final String PKG = "com.bt.bc03";
    private static final ComponentName SERVICE = new ComponentName(PKG, PKG + ".BTService");
    private TextView output;
    private boolean bound;
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            log("Conexión Binder establecida: " + name.flattenToShortString());
            try { log("Descriptor: " + binder.getInterfaceDescriptor()); }
            catch (RemoteException | SecurityException e) { log("Descriptor no accesible: " + e.getClass().getSimpleName()); }
        }
        @Override public void onServiceDisconnected(ComponentName name) { log("Servicio desconectado"); }
        @Override public void onNullBinding(ComponentName name) { log("Servicio devuelve Binder nulo"); }
        @Override public void onBindingDied(ComponentName name) { log("Conexión invalidada; desconectar y volver a intentar"); }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = (int)(16 * getResources().getDisplayMetrics().density);
        root.setPadding(p,p,p,p);
        setContentView(root);
        TextView title = new TextView(this);
        title.setText("Música BT | Diagnóstico 0.1"); title.setTextSize(22); root.addView(title);
        LinearLayout row = new LinearLayout(this); root.addView(row);
        button(row,"Inspeccionar", this::inspect);
        button(row,"Conectar BC03", this::connect);
        button(row,"Desconectar", this::disconnect);
        button(row,"Copiar", () -> {
            ClipboardManager cm = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Diagnóstico", output.getText()));
        });
        ScrollView scroll = new ScrollView(this); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        output = new TextView(this); output.setTextIsSelectable(true); scroll.addView(output);
        log("Prueba temporal. No modifica firmware ni envía comandos musicales. Usar estacionado.");
        inspect();
    }
    private void button(LinearLayout row,String label,Runnable action) {
        Button b = new Button(this); b.setText(label); b.setOnClickListener(v -> action.run()); row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
    }
    private void log(String s) { output.append(s + "\n"); }
    private void inspect() {
        log("Android API: " + Build.VERSION.SDK_INT + " | ABI: " + String.join(", ",Build.SUPPORTED_ABIS));
        for (String pkg : new String[]{PKG,"com.nwd.android.phone"}) {
            try { PackageInfo info = getPackageManager().getPackageInfo(pkg,0); log(pkg + " versión " + info.versionName); }
            catch (PackageManager.NameNotFoundException e) { log(pkg + " no visible o no instalado"); }
        }
        try {
            ServiceInfo info = getPackageManager().getServiceInfo(SERVICE,0);
            log("BC03: exportado=" + info.exported + "; habilitado=" + info.enabled + "; permiso=" + (info.permission == null ? "no declarado" : info.permission));
        } catch (PackageManager.NameNotFoundException e) { log("Servicio BC03 no visible o no encontrado"); }
    }
    private void connect() {
        if (bound) { log("Ya existe solicitud de conexión"); return; }
        Intent i = new Intent("com.bt.ACTION_START_SERVICE").setComponent(SERVICE);
        try { bound = bindService(i,connection,Context.BIND_AUTO_CREATE); log("Solicitud aceptada: " + bound + " (esperar callback)"); }
        catch (SecurityException e) { log("Acceso denegado por Android: " + e.getClass().getSimpleName()); }
        catch (RuntimeException e) { log("Error al conectar: " + e.getClass().getSimpleName()); }
    }
    private void disconnect() {
        if (bound) { unbindService(connection); bound = false; log("Desvinculado"); }
    }
    @Override protected void onDestroy() { if(bound) { unbindService(connection); bound=false; } super.onDestroy(); }
}
