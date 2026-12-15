package io.github.azazel5200.autobora.diagnostic;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Client-side discovery only; never open a GATT server or change radio state. */
final class BluetoothProbe {
    static final int REQUEST=34;
    private static final UUID SERVICE=UUID.fromString("67d5d701-4b3f-4c96-8b81-41ed5719b031");
    private final Activity activity;
    private final Consumer<String> log;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile boolean closed, running;
    private volatile int generation;
    private BluetoothLeScanner scanner;
    private ScanCallback callback;
    private int count;
    BluetoothProbe(Activity a,Consumer<String> l){activity=a;log=l;}
    private BluetoothAdapter adapter(){BluetoothManager m=activity.getSystemService(BluetoothManager.class);return m==null?null:m.getAdapter();}
    private boolean permitted(boolean scan){
        java.util.ArrayList<String> missing=new java.util.ArrayList<>();
        if(Build.VERSION.SDK_INT>=31){
            if(activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)missing.add(Manifest.permission.BLUETOOTH_CONNECT);
            if(scan&&activity.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN)!=PackageManager.PERMISSION_GRANTED)missing.add(Manifest.permission.BLUETOOTH_SCAN);
        }else if(scan&&activity.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if(missing.isEmpty())return true;
        activity.requestPermissions(missing.toArray(new String[0]),REQUEST);return false;
    }
    private void report(String text){if(!closed)log.accept(text);}
    @SuppressLint("MissingPermission")
    void inspect(){
        if(closed||!permitted(false))return;
        worker.execute(()->{
            try{
                boolean le=activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE);
                boolean classic=activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH);
                report("Funciones Android: Bluetooth clásico="+classic+" | BLE="+le);
                BluetoothAdapter a=adapter();
                if(a==null){report("Android no expone adaptador Bluetooth estándar.");return;}
                report("Adaptador: activo="+a.isEnabled()+" | publicidad múltiple="+a.isMultipleAdvertisementSupported()+" | vinculados="+a.getBondedDevices().size());
                if(Build.VERSION.SDK_INT>=30){
                    ActivityManager am=activity.getSystemService(ActivityManager.class);
                    if(am!=null)for(ApplicationExitInfo e:am.getHistoricalProcessExitReasons(activity.getPackageName(),0,3)){
                        report("Cierre anterior: motivo="+e.getReason()+" | estado="+e.getStatus()+" | "+new java.util.Date(e.getTimestamp()));
                    }
                }
            }catch(RuntimeException e){report("Bluetooth Android: "+e.getClass().getSimpleName()+": "+e.getMessage());}
        });
    }
    @SuppressLint("MissingPermission")
    void start(){
        if(closed||!permitted(true))return;
        if(running){report("Búsqueda BLE ya solicitada.");return;}
        running=true; count=0; final int token=++generation;
        report("Búsqueda BLE de cliente (12 s). No se abre servidor GATT.");
        main.postDelayed(()->{if(running&&generation==token){report("Fin de ventana BLE. Anuncios recibidos: "+count);stop();}},12000);
        worker.execute(()->{
            if(closed||!running||generation!=token)return;
            try{
                BluetoothAdapter a=adapter();
                if(a==null||!a.isEnabled()){report("Adaptador ausente o apagado.");finish(token);return;}
                scanner=a.getBluetoothLeScanner();
                if(scanner==null){report("Android no ofrece escáner BLE.");finish(token);return;}
                callback=new ScanCallback(){
                    @Override public void onScanResult(int type,ScanResult result){
                        main.post(()->{
                            if(!running||generation!=token)return;
                            count++;
                            if(count==1)report("BLE: primer anuncio recibido.");
                            ScanRecord record=result.getScanRecord();
                            if(record!=null&&record.getServiceUuids()!=null&&record.getServiceUuids().contains(new ParcelUuid(SERVICE)))report("BLE: servicio de prueba AutoBora detectado.");
                        });
                    }
                    @Override public void onScanFailed(int code){main.post(()->{if(running&&generation==token){report("Escaneo BLE rechazado: "+code);stop();}});}
                };
                if(!running||generation!=token)return;
                scanner.startScan(null,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build(),callback);
                report("Solicitud de escaneo enviada.");
            }catch(RuntimeException e){report("Escaneo BLE: "+e.getClass().getSimpleName()+": "+e.getMessage());finish(token);}
        });
    }
    private void finish(int token){main.post(()->{if(running&&generation==token)stop();});}
    @SuppressLint("MissingPermission")
    private void stopNative(){
        try{if(scanner!=null&&callback!=null)scanner.stopScan(callback);}catch(RuntimeException e){report("Detener BLE: "+e.getClass().getSimpleName());}
        scanner=null;callback=null;
    }
    void stop(){
        if(closed||!running)return;
        running=false;generation++;
        report("Búsqueda BLE detenida (interfaz).");
        worker.execute(this::stopNative);
    }
    void close(){
        if(closed)return;
        closed=true;running=false;generation++;main.removeCallbacksAndMessages(null);
        worker.execute(this::stopNative);worker.shutdown();
    }
}
