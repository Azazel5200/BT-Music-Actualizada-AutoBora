package io.github.azazel5200.autobora.diagnostic;

import android.app.Activity;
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
    private TextView output, metadata;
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
                case 5: log("Evento reproducción: "+data.readInt()); break;
                case 6:
                    String title=data.readString(), artist=data.readString(), album=data.readString(), position=data.readString(), duration=data.readString();
                    String info="Título: "+title+"\nArtista: "+artist+"\nÁlbum: "+album+"\nPosición / duración (valor original): "+position+" / "+duration;
                    runOnUiThread(()->{if(active) metadata.setText(info);});
                    log("Metadatos recibidos: "+title+" | "+artist+" | "+album+" | "+position+" / "+duration);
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
                    log("Callback registrado"); readStatus(binder); call(binder,QUERY,null,null,false); log("Consulta de metadatos enviada");
                } catch(Exception e) { error(e); }
            });
        }
        @Override public void onServiceDisconnected(ComponentName name) { remote=null; registered=null; log("Servicio desconectado"); }
        @Override public void onNullBinding(ComponentName name) { remote=null; log("Binder nulo"); }
        @Override public void onBindingDied(ComponentName name) { remote=null; registered=null; log("Conexión invalidada; desconectar y volver a conectar"); }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int p=(int)(12*getResources().getDisplayMetrics().density); root.setPadding(p,p,p,p); setContentView(root);
        TextView title=new TextView(this); title.setText("Música BT | Diagnóstico 0.2"); title.setTextSize(22); root.addView(title);
        LinearLayout a=new LinearLayout(this); root.addView(a);
        button(a,"Conectar",this::connect); button(a,"Estado",()->submit(this::readStatus)); button(a,"Metadatos",()->submit(b->{call(b,QUERY,null,null,false);log("Consulta enviada");})); button(a,"Desconectar",this::disconnect);
        LinearLayout m=new LinearLayout(this); root.addView(m);
        button(m,"Anterior",()->control(3)); button(m,"Reproducir",()->control(4)); button(m,"Pausar",()->control(1)); button(m,"Siguiente",()->control(2));
        LinearLayout n=new LinearLayout(this); root.addView(n);
        button(n,"Lista (prueba)",()->submit(b->{call(b,PLAYLIST,null,null,false);log("Lista solicitada; esperar eventos");})); button(n,"Carpetas (prueba)",()->submit(b->{call(b,FOLDERS,null,null,false);log("Carpetas solicitadas; BC03 puede devolver la misma lista");})); button(n,"Copiar",()->{ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE); if(cm!=null)cm.setPrimaryClip(ClipData.newPlainText("Diagnóstico",output.getText()));});
        ScrollView scroll=new ScrollView(this); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); scroll.addView(body);
        metadata=new TextView(this); metadata.setTextSize(18); metadata.setText("Esperando metadatos"); body.addView(metadata);
        output=new TextView(this); output.setTextIsSelectable(true); body.addView(output);
        log("Usar estacionado, con Música BT original activa y Poweramp reproduciendo. Sin cambios de firmware.");
        inspect();
    }
    private void button(LinearLayout row,String label,Runnable action) { Button b=new Button(this); b.setText(label); b.setOnClickListener(v->action.run()); row.addView(b,new LinearLayout.LayoutParams(0,-2,1)); }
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
    private void readStatus(IBinder b) throws RemoteException {
        log("A2DP="+call(b,A2DP,null,null,true)+" | AVRCP="+call(b,AVRCP,null,null,true)+" | Reproduciendo="+call(b,PLAYING,null,null,true)+" | SPP conectado="+call(b,SPP,null,null,true));
    }
    private void control(int command) { submit(b->{ if(!call(b,A2DP,null,null,true)){log("A2DP no conectado; comando omitido");return;} log("Control "+command+" aceptado: "+call(b,CONTROL,command,null,true)); }); }
    private void disconnect() {
        remote=null;
        worker.execute(()->{
            IBinder r=registered; registered=null;
            if(r!=null)try{call(r,UNREGISTER,null,callback,false);}catch(Exception e){error(e);}
            runOnUiThread(()->{if(bound){unbindService(connection);bound=false;}log("Desvinculado");});
        });
    }
    @Override protected void onDestroy(){active=false; remote=null; worker.execute(()->{IBinder r=registered;registered=null;if(r!=null)try{call(r,UNREGISTER,null,callback,false);}catch(Exception ignored){} });if(bound){unbindService(connection);bound=false;}worker.shutdown();super.onDestroy();}
}
