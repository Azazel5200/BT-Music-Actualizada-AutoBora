package io.github.azazel5200.autobora.diagnostic;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Consumer;

/** Temporary, read-only GATT test; no personal data, pairing changes or scanning. */
final class BluetoothProbe {
    static final int REQUEST=34;
    private static final UUID SERVICE=UUID.fromString("67d5d701-4b3f-4c96-8b81-41ed5719b031");
    private static final UUID VALUE=UUID.fromString("67d5d702-4b3f-4c96-8b81-41ed5719b031");
    private final Activity activity;
    private final Consumer<String> log;
    private final Handler main=new Handler(Looper.getMainLooper());
    private BluetoothGattServer server;
    private BluetoothLeAdvertiser advertiser;
    private boolean running;
    private final Runnable timeout=this::expire;
    private void expire(){stop();log.accept("Prueba BLE finalizada por tiempo (120 s).");}
    BluetoothProbe(Activity a,Consumer<String> l){activity=a;log=l;}
    private BluetoothManager manager(){return activity.getSystemService(BluetoothManager.class);}
    private BluetoothAdapter adapter(){BluetoothManager m=manager();return m==null?null:m.getAdapter();}
    private boolean permitted(boolean advertise){
        if(Build.VERSION.SDK_INT<31)return true;
        java.util.ArrayList<String> missing=new java.util.ArrayList<>();
        if(activity.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)missing.add(Manifest.permission.BLUETOOTH_CONNECT);
        if(advertise&&activity.checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE)!=PackageManager.PERMISSION_GRANTED)missing.add(Manifest.permission.BLUETOOTH_ADVERTISE);
        if(missing.isEmpty())return true;
        activity.requestPermissions(missing.toArray(new String[0]),REQUEST);return false;
    }
    @SuppressLint("MissingPermission")
    void inspect(){
        boolean le=activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE);
        boolean classic=activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH);
        log.accept("Funciones Android: Bluetooth clásico="+classic+" | BLE="+le);
        if(!permitted(false))return;
        try{
            BluetoothAdapter a=adapter();
            if(a==null){log.accept("Android no expone adaptador Bluetooth estándar.");return;}
            log.accept("Adaptador estándar: activo="+a.isEnabled()+" | publicidad múltiple="+a.isMultipleAdvertisementSupported()+" | dispositivos vinculados="+a.getBondedDevices().size());
        }catch(RuntimeException e){log.accept("Bluetooth Android: "+e.getClass().getSimpleName());}
    }
    private final AdvertiseCallback advertising=new AdvertiseCallback(){
        @Override public void onStartSuccess(AdvertiseSettings settings){main.post(()->{if(running)log.accept("BLE anunciado: servicio "+SERVICE+" | buscar desde el celular; prueba de 120 s.");});}
        @Override public void onStartFailure(int error){main.post(()->{if(running){log.accept("Publicidad BLE rechazada: "+error);stop();}});}
    };
    private final BluetoothGattServerCallback callback=new BluetoothGattServerCallback(){
        @Override public void onServiceAdded(int status,BluetoothGattService service){main.post(()->{
            if(!running)return;
            if(status!=BluetoothGatt.GATT_SUCCESS){log.accept("Registro GATT falló: "+status);stop();return;}
            advertise();
        });}
        @Override public void onConnectionStateChange(BluetoothDevice device,int status,int newState){main.post(()->{if(running)log.accept("BLE estado="+newState+" | resultado="+status);});}
        @SuppressLint("MissingPermission")
        @Override public void onCharacteristicReadRequest(BluetoothDevice device,int requestId,int offset,BluetoothGattCharacteristic characteristic){
            main.post(()->{
                if(!running||server==null)return;
                byte[] bytes="AUTOBORA-03-OK".getBytes(StandardCharsets.US_ASCII);
                try{
                    if(!VALUE.equals(characteristic.getUuid()))server.sendResponse(device,requestId,BluetoothGatt.GATT_FAILURE,offset,null);
                    else if(offset<0||offset>bytes.length)server.sendResponse(device,requestId,BluetoothGatt.GATT_INVALID_OFFSET,offset,null);
                    else {server.sendResponse(device,requestId,BluetoothGatt.GATT_SUCCESS,offset,java.util.Arrays.copyOfRange(bytes,offset,bytes.length));log.accept("BLE: lectura de prueba recibida desde el celular.");}
                }catch(RuntimeException e){log.accept("Respuesta GATT: "+e.getClass().getSimpleName());}
            });
        }
    };
    @SuppressLint("MissingPermission")
    void start(){
        if(running){log.accept("Prueba BLE ya activa.");return;}
        if(!permitted(true))return;
        try{
            BluetoothAdapter a=adapter();BluetoothManager m=manager();
            if(a==null||m==null||!a.isEnabled()){log.accept("Adaptador estándar ausente o apagado; no se modifica su estado.");return;}
            advertiser=a.getBluetoothLeAdvertiser();
            if(advertiser==null){log.accept("Android no ofrece publicidad BLE.");return;}
            running=true;server=m.openGattServer(activity,callback);
            if(server==null){log.accept("No se pudo abrir servidor GATT.");stop();return;}
            BluetoothGattService service=new BluetoothGattService(SERVICE,BluetoothGattService.SERVICE_TYPE_PRIMARY);
            service.addCharacteristic(new BluetoothGattCharacteristic(VALUE,BluetoothGattCharacteristic.PROPERTY_READ,BluetoothGattCharacteristic.PERMISSION_READ));
            if(!server.addService(service)){log.accept("No se pudo añadir servicio GATT.");stop();return;}
            main.postDelayed(timeout,120000);
            log.accept("Registrando servicio BLE de prueba.");
        }catch(RuntimeException e){log.accept("Prueba BLE: "+e.getClass().getSimpleName());stop();}
    }
    @SuppressLint("MissingPermission")
    private void advertise(){
        try{
            AdvertiseSettings settings=new AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED).setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_LOW).setConnectable(true).setTimeout(120000).build();
            AdvertiseData data=new AdvertiseData.Builder().addServiceUuid(new ParcelUuid(SERVICE)).build();
            advertiser.startAdvertising(settings,data,advertising);
        }catch(RuntimeException e){log.accept("Publicidad BLE: "+e.getClass().getSimpleName());stop();}
    }
    @SuppressLint("MissingPermission")
    void stop(){
        boolean was=running;running=false;main.removeCallbacks(timeout);
        try{if(advertiser!=null)advertiser.stopAdvertising(advertising);}catch(RuntimeException ignored){}
        try{if(server!=null)server.close();}catch(RuntimeException ignored){}
        advertiser=null;server=null;if(was)log.accept("Prueba BLE detenida.");
    }
}
