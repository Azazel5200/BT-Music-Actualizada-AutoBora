package io.github.azazel5200.autobora.diagnostic;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.Gravity;
import java.util.Locale;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String PKG = "com.bt.bc03", FEATURE = "com.bt.BTFeature", CALLBACK = "com.bt.BTMusicCallback";
    private static final ComponentName SERVICE = new ComponentName(PKG, PKG + ".BTService");
    private static final int CONTROL=24, PLAYING=25, A2DP=37, AVRCP=38, SPP=51, QUERY=62, REGISTER=68, UNREGISTER=69, PLAYLIST=70, FOLDERS=71;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView output, titleText, artistText, albumText, timeText, stateText;
    private ProgressBar progress;
    private LinearLayout playerPanel, diagnostics;
    private boolean playing, connected;
    private String lastTrack="";
    private long positionMs=-1, durationMs=-1, sampleAt;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private BluetoothProbe probe;
    private SppProbe spp;
    private final Runnable ticker = new Runnable() { public void run() { if(active) { drawProgress(); ui.postDelayed(this, 500); } } };
    private volatile IBinder remote;
    private boolean bound;
    private volatile boolean active=true;
    private volatile IBinder registered;
    private volatile boolean compatible;
    private final Binder callback = new Binder() {
        { attachInterface(null, CALLBACK); }
        @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if(code == INTERFACE_TRANSACTION) { if(reply!=null) reply.writeString(CALLBACK); return true; }
            if(code<1 || code>8) return super.onTransact(code,data,reply,flags);
            data.enforceInterface(CALLBACK);
            switch(code) {
                case 1:
                    if(data.readInt()!=0) { int id=data.readInt(); String name=data.readString(); log("Elemento: "+id+" | "+name); } break;
                case 2: log("Fin de lista"); break;
                case 3: log("Evento A2DP: "+data.readInt()); break;
                case 4: log("Evento AVRCP: "+data.readInt()); break;
                case 5: log("Evento reproducción: "+data.readInt()); runOnUiThread(()->{if(active && remote!=null)submit(MainActivity.this::readStatus);}); break;
                case 6:
                    String title=data.readString(), artist=data.readString(), album=data.readString(), position=data.readString(), duration=data.readString();
                    runOnUiThread(()->{if(active) updateTrack(title,artist,album,position,duration);});
                    
                    break;
                case 7: log("Evento volumen: "+data.readInt()); break;
                case 8: log("Respuesta lista: "+data.readInt()+", "+data.readInt()+", "+data.readInt()+" | "+data.readString()+" | "+data.readString()); break;
                default: return false;
            }
            if(reply!=null) reply.writeNoException();
            return true;
        }
    };
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            remote=binder;
            log("Binder conectado: "+name.flattenToShortString());
            worker.execute(()->{
                try {
                    String descriptor=binder.getInterfaceDescriptor();
                    log("Descriptor: "+descriptor);
                    if(!FEATURE.equals(descriptor) || !compatible) { log("Versión o interfaz no validada; comandos desactivados"); return; }
                    if(remote!=binder) return;
                    call(binder,REGISTER,null,callback,false); registered=binder;
                    log("Callback registrado"); runOnUiThread(()->{if(active && remote==binder){connected=true; renderState();}}); readStatus(binder); call(binder,QUERY,null,null,false); log("Consulta de metadatos enviada");
                } catch(Exception e) { error(e); }
            });
        }
        @Override public void onServiceDisconnected(ComponentName name) { remote=null; registered=null; runOnUiThread(()->resetConnection()); log("Servicio desconectado"); }
        @Override public void onNullBinding(ComponentName name) { remote=null; runOnUiThread(()->resetConnection()); log("Binder nulo"); }
        @Override public void onBindingDied(ComponentName name) { remote=null; registered=null; runOnUiThread(()->resetConnection()); log("Conexión invalidada; desconectar y volver a conectar"); }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int p=dp(12); root.setPadding(p,p,p,p); root.setBackgroundColor(0xff121416); setContentView(root);
        LinearLayout top=new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL); root.addView(top);
        TextView heading=text("Música BT  |  0.4.1",20,0xffeeeeee); heading.setTypeface(null,Typeface.BOLD);
        top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        stateText=text("Desconectado",14,0xffb5b5b5); top.addView(stateText);
        button(top,"Conectar",this::connect); button(top,"Diagnóstico",this::toggleDiagnostics);
        playerPanel=new LinearLayout(this); playerPanel.setOrientation(LinearLayout.VERTICAL);
        root.addView(playerPanel,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout center=new LinearLayout(this); center.setGravity(Gravity.CENTER_VERTICAL);
        playerPanel.addView(center,new LinearLayout.LayoutParams(-1,0,1));
        TextView art=text("♫",65,0xffed554b); art.setGravity(Gravity.CENTER);
        GradientDrawable tile=new GradientDrawable(); tile.setColor(0xff24282c); tile.setCornerRadius(dp(12)); art.setBackground(tile);
        LinearLayout.LayoutParams artParams=new LinearLayout.LayoutParams(dp(150),dp(150)); artParams.setMargins(0,0,dp(22),0); center.addView(art,artParams);
        LinearLayout info=new LinearLayout(this); info.setOrientation(LinearLayout.VERTICAL);
        center.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        titleText=text("Esperando música",29,0xfff5f5f5); titleText.setTypeface(null,Typeface.BOLD); titleText.setMaxLines(2); info.addView(titleText);
        artistText=text("—",21,0xffdedede); artistText.setMaxLines(2); info.addView(artistText);
        albumText=text("—",16,0xff9b9b9b); albumText.setMaxLines(1); info.addView(albumText);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000); progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffe84e42)); playerPanel.addView(progress,new LinearLayout.LayoutParams(-1,dp(14)));
        timeText=text("--:--  /  --:--",16,0xffdedede); timeText.setGravity(Gravity.CENTER); playerPanel.addView(timeText);
        LinearLayout controls=new LinearLayout(this); playerPanel.addView(controls);
        button(controls,"Anterior",()->control(3)); button(controls,"Reproducir",()->control(4)); button(controls,"Pausar",()->control(1)); button(controls,"Siguiente",()->control(2));
        diagnostics=new LinearLayout(this); diagnostics.setOrientation(LinearLayout.VERTICAL); diagnostics.setVisibility(View.GONE); root.addView(diagnostics,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout a=new LinearLayout(this); diagnostics.addView(a);
        button(a,"Estado",()->submit(this::readStatus)); button(a,"Metadatos",()->submit(b->{call(b,QUERY,null,null,false);log("Consulta enviada");})); button(a,"Desconectar",this::disconnect);
        LinearLayout n=new LinearLayout(this); diagnostics.addView(n);
        button(n,"Lista (prueba)",()->submit(b->{call(b,PLAYLIST,null,null,false);log("Lista solicitada; esperar eventos");})); button(n,"Carpetas (prueba)",()->submit(b->{call(b,FOLDERS,null,null,false);log("Carpetas solicitadas; BC03 puede devolver la misma lista");})); button(n,"Copiar",()->{ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE); if(cm!=null)cm.setPrimaryClip(ClipData.newPlainText("Diagnóstico",output.getText()));});
        LinearLayout b=new LinearLayout(this); diagnostics.addView(b);
        probe=new BluetoothProbe(this,this::log);
        button(b,"Identidad BT",()->{probe.inspect(); if(compatible)submit(this::readIdentity);});
        spp=new SppProbe(this,this::log);
        button(b,"Escuchar SPP",()->spp.listen()); button(b,"Conectar SPP",()->spp.choose()); button(b,"Detener SPP",()->spp.stop());
        ScrollView scroll=new ScrollView(this); diagnostics.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        output=text("",14,0xffdddddd); output.setTextIsSelectable(true); scroll.addView(output);
        log("Usar estacionado. SPP prueba PING/PONG entre dispositivos vinculados. Sin Wi-Fi ni cambios de firmware.");
        inspect(); ui.post(ticker); if(compatible)connect();else toggleDiagnostics();
    }
    private int dp(int value){return (int)(value*getResources().getDisplayMetrics().density+0.5f);}
    private TextView text(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;}
    private void button(LinearLayout row,String label,Runnable action) { Button b=new Button(this); b.setText(label); b.setAllCaps(false); b.setTextSize(15); b.setOnClickListener(v->action.run()); row.addView(b,new LinearLayout.LayoutParams(0,-2,1)); }
    private void toggleDiagnostics(){boolean show=diagnostics.getVisibility()!=View.VISIBLE; diagnostics.setVisibility(show?View.VISIBLE:View.GONE);playerPanel.setVisibility(show?View.GONE:View.VISIBLE);}
    private void renderState(){if(stateText!=null)stateText.setText(!connected?"Desconectado":playing?"BC03 · Reproduciendo":"BC03 · Conectado");}
    private void resetConnection(){connected=false;playing=false;renderState();}
    private long parseTime(String value){try{long t=Long.parseLong(value);return t>=0&&t<=604800000L?t:-1;}catch(Exception e){return -1;}}
    private void updateTrack(String title,String artist,String album,String pos,String dur){
        titleText.setText(title==null||title.isEmpty()?"Sin título":title);artistText.setText(artist==null?"—":artist);albumText.setText(album==null?"—":album);
        String track=String.valueOf(title)+" | "+artist+" | "+album; if(!track.equals(lastTrack)){lastTrack=track;log("Canción: "+track);}
        positionMs=parseTime(pos);durationMs=parseTime(dur);sampleAt=SystemClock.elapsedRealtime();drawProgress();
    }
    private long displayPosition(){if(positionMs<0)return -1;long p=positionMs+(playing&&connected?Math.min(5000L,Math.max(0L,SystemClock.elapsedRealtime()-sampleAt)):0L);return durationMs>0?Math.min(p,durationMs):p;}
    private String formatTime(long value){if(value<0)return "--:--";long sec=value/1000;return sec>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",sec/3600,(sec/60)%60,sec%60):String.format(Locale.ROOT,"%d:%02d",sec/60,sec%60);}
    private void drawProgress(){if(progress==null)return;long p=displayPosition();progress.setProgress(p>=0&&durationMs>0?(int)Math.min(1000L,p*1000L/durationMs):0);timeText.setText(formatTime(p)+"  /  "+formatTime(durationMs));}
    private void setPlaying(boolean value){if(playing!=value){positionMs=displayPosition();sampleAt=SystemClock.elapsedRealtime();playing=value;}renderState();drawProgress();}
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){super.onRequestPermissionsResult(requestCode,permissions,results);if(requestCode==BluetoothProbe.REQUEST||requestCode==SppProbe.REQUEST)log("Permisos Bluetooth actualizados; pulsa de nuevo el botón de prueba.");}
    private void log(String s) { runOnUiThread(()->{ if(!active||output==null)return; if(output.length()>24000) output.setText(output.getText().subSequence(8000,output.length())); output.append(s+"\n"); }); }
    private void error(Exception e) { log("Error: "+e.getClass().getSimpleName()+": "+e.getMessage()); }
    private void inspect() {
        log("Android API "+Build.VERSION.SDK_INT+" | ABI "+String.join(", ",Build.SUPPORTED_ABIS));
        try { PackageInfo info=getPackageManager().getPackageInfo(PKG,0); compatible="1.3.9".equals(info.versionName); log("BC03 "+info.versionName+" | interfaz validada estáticamente: "+compatible); }
        catch(PackageManager.NameNotFoundException e) { log("BC03 no visible"); }
    }
    private void connect() {
        if(bound){ log("Conexión ya solicitada"); return; }
        if(!compatible){log("BC03 no coincide con versión 1.3.9");return;}
        try { bound=bindService(new Intent("com.bt.ACTION_START_SERVICE").setComponent(SERVICE),connection,Context.BIND_AUTO_CREATE); log("Solicitud aceptada: "+bound); }
        catch(RuntimeException e){error(e);}
    }
    private interface Work { void run(IBinder b) throws Exception; }
    private void submit(Work work) {
        IBinder b=remote;
        if(b==null||!compatible){log("Conectar BC03 primero");return;}
        worker.execute(()->{try{if(remote!=b||!FEATURE.equals(b.getInterfaceDescriptor()))return;work.run(b);}catch(Exception e){error(e);}});
    }
    private boolean call(IBinder b,int code,Integer arg,IBinder cb,boolean result) throws RemoteException {
        Parcel data=Parcel.obtain(), reply=Parcel.obtain();
        try {
            data.writeInterfaceToken(FEATURE); if(arg!=null)data.writeInt(arg); if(cb!=null)data.writeStrongBinder(cb);
            if(!b.transact(code,data,reply,0))throw new RemoteException("Transacción no disponible: "+code);
            reply.readException(); return result && reply.readInt()!=0;
        } finally { reply.recycle(); data.recycle(); }
    }
    private Parcel identityReply(IBinder binder,int code) throws RemoteException {
        Parcel request=Parcel.obtain(), reply=Parcel.obtain();
        boolean success=false;
        try {
            request.writeInterfaceToken(FEATURE);
            if(!binder.transact(code,request,reply,0))throw new RemoteException("Consulta no disponible: "+code);
            reply.readException(); success=true; return reply;
        } finally { request.recycle(); if(!success)reply.recycle(); }
    }
    private String addressSuffix(String value){
        if(value==null||!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(value.toUpperCase(Locale.ROOT)))return "no disponible";
        return "XX:XX:XX:"+value.substring(9).toUpperCase(Locale.ROOT);
    }
    @android.annotation.SuppressLint("MissingPermission")
    private void readIdentity(IBinder b) throws RemoteException {
        Parcel reply=identityReply(b,87);
        try {log("BC03 módulo (valor original): "+reply.readInt());} finally {reply.recycle();}
        reply=identityReply(b,21);
        try {log("BC03 dirección local: "+addressSuffix(reply.readString()));} finally {reply.recycle();}
        String address;
        boolean paired;
        reply=identityReply(b,39);
        try {
            if(reply.readInt()==0){log("BC03 no devuelve dispositivo conectado.");return;}
            address=reply.readString();reply.readString();reply.readInt();reply.readInt();paired=reply.readInt()!=0;
            log("BC03 remoto: "+addressSuffix(address)+" | vinculado="+paired);
        } finally {reply.recycle();}
        if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){log("Conceder permiso Bluetooth y repetir Identidad BT.");return;}
        try{
            android.bluetooth.BluetoothManager manager=getSystemService(android.bluetooth.BluetoothManager.class);
            android.bluetooth.BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
            if(adapter==null||address==null||!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(address.toUpperCase(Locale.ROOT))){log("No se puede comparar la identidad con Android.");return;}
            boolean found=false;
            for(android.bluetooth.BluetoothDevice dev:adapter.getBondedDevices())if(address.equalsIgnoreCase(dev.getAddress())){found=true;break;}
            int state=adapter.getRemoteDevice(address.toUpperCase(Locale.ROOT)).getBondState();
            log("Remoto BC03 en lista Android="+found+" | estado vínculo Android="+state+" (10=no, 11=proceso, 12=vinculado)");
        }catch(RuntimeException e){log("Comparación Android: "+e.getClass().getSimpleName());}
    }
    private void readStatus(IBinder b) throws RemoteException {
        boolean a=call(b,A2DP,null,null,true), v=call(b,AVRCP,null,null,true), p=call(b,PLAYING,null,null,true), sp=call(b,SPP,null,null,true); log("A2DP="+a+" | AVRCP="+v+" | Reproduciendo="+p+" | SPP conectado="+sp); runOnUiThread(()->{if(active&&remote==b)setPlaying(p);});
    }
    private void control(int command) { submit(b->{ if(!call(b,A2DP,null,null,true)){log("A2DP no conectado; comando omitido");return;} log("Control "+command+" aceptado: "+call(b,CONTROL,command,null,true)); readStatus(b); }); }
    private void disconnect() {
        remote=null; resetConnection();
        worker.execute(()->{
            IBinder r=registered; registered=null;
            if(r!=null)try{call(r,UNREGISTER,null,callback,false);}catch(Exception e){error(e);}
            runOnUiThread(()->{if(bound){unbindService(connection);bound=false;}log("Desvinculado");});
        });
    }
    @Override protected void onDestroy(){active=false; ui.removeCallbacks(ticker); if(probe!=null)probe.close(); if(spp!=null)spp.close(); remote=null; worker.execute(()->{IBinder r=registered;registered=null;if(r!=null)try{call(r,UNREGISTER,null,callback,false);}catch(Exception ignored){} });if(bound){unbindService(connection);bound=false;}worker.shutdown();super.onDestroy();}
}
