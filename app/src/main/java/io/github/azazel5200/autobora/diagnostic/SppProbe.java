package io.github.azazel5200.autobora.diagnostic;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.content.pm.PackageManager;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** One authenticated RFCOMM ping on an existing bond, no music or library data. */
final class SppProbe {
    static final int REQUEST=35;
    private static final UUID UUID_TEST=UUID.fromString("67d5d703-4b3f-4c96-8b81-41ed5719b031");
    private final Activity activity;
    private final Consumer<String> log;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newCachedThreadPool();
    private Session current;
    private boolean closed, selecting;
    private static final class Session {
        private boolean cancelled;
        private final ArrayList<Closeable> resources=new ArrayList<>();
        synchronized boolean add(Closeable c){
            if(cancelled){try{c.close();}catch(IOException ignored){}return false;}
            resources.add(c);return true;
        }
        void cancel(){
            ArrayList<Closeable> copy;
            synchronized(this){cancelled=true;copy=new ArrayList<>(resources);resources.clear();}
            for(int i=copy.size()-1;i>=0;i--)try{copy.get(i).close();}catch(IOException ignored){}
        }
    }
    SppProbe(Activity a,Consumer<String> l){activity=a;log=l;}
    private BluetoothAdapter adapter(){BluetoothManager m=activity.getSystemService(BluetoothManager.class);return m==null?null:m.getAdapter();}
    private boolean permitted(){
        if(Build.VERSION.SDK_INT<31||activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED)return true;
        activity.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},REQUEST);return false;
    }
    private void message(String text){main.post(()->{if(!closed)log.accept(text);});}
    private boolean ready(){
        if(closed)return false;
        if(current!=null||selecting){message("SPP: hay una prueba activa.");return false;}
        return permitted();
    }
    private Session begin(String label){
        Session s=new Session();current=s;message(label);
        main.postDelayed(()->{if(current==s){message("SPP: tiempo agotado.");finish(s);}},40000);
        return s;
    }
    private void finish(Session s){
        if(current==s)current=null;
        worker.execute(s::cancel);
    }
    private void complete(Session s,String result){
        main.post(()->{if(!closed&&current==s){message(result);finish(s);}});
    }
    @SuppressLint("MissingPermission")
    void listen(){
        if(!ready())return;
        Session s=begin("SPP: abriendo servidor seguro (40 s).");
        worker.execute(()->{
            try{
                BluetoothAdapter a=adapter();
                if(a==null||!a.isEnabled())throw new IOException("Adaptador no disponible");
                BluetoothServerSocket server=a.listenUsingRfcommWithServiceRecord("AutoBoraTest",UUID_TEST);
                if(!s.add(server))return;
                message("SPP: servidor listo. Conectar desde el autoradio.");
                BluetoothSocket socket=server.accept(35000);
                if(!s.add(socket))return;
                if(socket.getRemoteDevice().getBondState()!=BluetoothDevice.BOND_BONDED)throw new IOException("Dispositivo no vinculado");
                DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());
                if(!"AUTOBORA-PING-04".equals(in.readUTF()))throw new IOException("Mensaje de prueba incorrecto");
                out.writeUTF("AUTOBORA-PONG-04");out.flush();
                complete(s,"SPP: PING recibido y PONG enviado.");
            }catch(IOException|RuntimeException e){complete(s,"SPP servidor: "+e.getClass().getSimpleName()+" | "+e.getMessage());}
            finally{s.cancel();}
        });
    }
    @SuppressLint("MissingPermission")
    void choose(){
        if(!ready())return;
        selecting=true;
        worker.execute(()->{
            try{
                BluetoothAdapter a=adapter();
                if(a==null||!a.isEnabled())throw new IOException("Adaptador no disponible");
                ArrayList<BluetoothDevice> devices=new ArrayList<>(a.getBondedDevices());
                String[] names=new String[devices.size()];
                for(int i=0;i<devices.size();i++){String n=devices.get(i).getName();names[i]=(n==null?"Dispositivo":n)+" ("+devices.get(i).getAddress()+")";}
                main.post(()->{
                    selecting=false;
                    if(closed||activity.isFinishing()||activity.isDestroyed())return;
                    if(devices.isEmpty()){message("SPP: no hay dispositivos vinculados en Android.");return;}
                    new AlertDialog.Builder(activity).setTitle("Selecciona tu Samsung").setItems(names,(d,i)->{if(ready())connect(devices.get(i));}).setNegativeButton("Cancelar",null).show();
                });
            }catch(IOException|RuntimeException e){main.post(()->selecting=false);message("SPP: "+e.getClass().getSimpleName()+" | "+e.getMessage());}
        });
    }
    @SuppressLint("MissingPermission")
    private void connect(BluetoothDevice device){
        Session s=begin("SPP: conectando al dispositivo elegido (40 s).");
        worker.execute(()->{
            try{
                if(device.getBondState()!=BluetoothDevice.BOND_BONDED)throw new IOException("Dispositivo no vinculado");
                BluetoothSocket socket=device.createRfcommSocketToServiceRecord(UUID_TEST);
                if(!s.add(socket))return;
                socket.connect();message("SPP: conexión RFCOMM establecida.");
                DataOutputStream out=new DataOutputStream(socket.getOutputStream());DataInputStream in=new DataInputStream(socket.getInputStream());
                out.writeUTF("AUTOBORA-PING-04");out.flush();
                if(!"AUTOBORA-PONG-04".equals(in.readUTF()))throw new IOException("Respuesta incorrecta");
                complete(s,"SPP: PONG recibido. Canal bidireccional confirmado.");
            }catch(IOException|RuntimeException e){complete(s,"SPP cliente: "+e.getClass().getSimpleName()+" | "+e.getMessage());}
            finally{s.cancel();}
        });
    }
    void stop(){if(current!=null){Session s=current;finish(s);message("SPP: prueba detenida.");}}
    void close(){closed=true;main.removeCallbacksAndMessages(null);if(current!=null){Session s=current;current=null;worker.execute(s::cancel);}worker.shutdown();}
}
