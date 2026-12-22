package io.github.lezed1976ai.mydroidbot;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Intent;
import android.location.LocationManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.ArrayAdapter;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Recherche, connexion et échanges Bluetooth LE avec le droïde. Tout s'exécute sur le fil de l'interface. */
@SuppressLint("MissingPermission") // les autorisations sont demandées dans chercher()
class DroideBle {
    private static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    private final MainActivity act;
    private final Handler fil = new Handler(Looper.getMainLooper());
    private final BluetoothAdapter radio;
    private BluetoothGatt gatt;
    private boolean pret;
    private int idConnexion, idEcriture, idNotif, idRecherche;
    private String prefixe;
    private ScanCallback scan;
    private AlertDialog liste;

    DroideBle(MainActivity a) {
        act = a;
        BluetoothManager m = a.getSystemService(BluetoothManager.class);
        radio = m == null ? null : m.getAdapter();
    }

    /* ---------- recherche ---------- */
    void chercher(int id, String pre) {
        fermer();
        if (radio == null) { act.refuser(id, "ce téléphone n'a pas de Bluetooth", "NotSupportedError"); return; }
        idRecherche = id;
        prefixe = pre;
        String[] droits = Build.VERSION.SDK_INT >= 31
                ? new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
                : new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
        act.autoriser(droits, ok -> {
            if (!ok) {
                echecRecherche(Build.VERSION.SDK_INT >= 31
                        ? "autorisez « Appareils à proximité » pour MyDroidBot dans les paramètres du téléphone"
                        : "autorisez la localisation pour MyDroidBot dans les paramètres du téléphone", "NotAllowedError");
            } else if (radio.isEnabled()) balayer();
            else act.startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), MainActivity.DEM_BLUETOOTH);
        });
    }

    void bluetoothActive(boolean ok) {
        if (ok) fil.postDelayed(this::balayer, 400);
        else echecRecherche("activez le Bluetooth", "NotAllowedError");
    }

    private void echecRecherche(String m, String nom) {
        int id = idRecherche;
        idRecherche = 0;
        if (id != 0) act.refuser(id, m, nom);
    }

    private void balayer() {
        if (idRecherche == 0 || act.isFinishing()) return;
        if (Build.VERSION.SDK_INT >= 28 && Build.VERSION.SDK_INT < 31) {
            LocationManager l = act.getSystemService(LocationManager.class);
            if (l != null && !l.isLocationEnabled()) {
                echecRecherche("activez la localisation du téléphone, Android l'exige pour chercher en Bluetooth", "NotAllowedError");
                return;
            }
        }
        BluetoothLeScanner s = radio.getBluetoothLeScanner();
        if (s == null) { echecRecherche("le Bluetooth n'est pas prêt", "NetworkError"); return; }
        List<BluetoothDevice> trouves = new ArrayList<>();
        ArrayAdapter<String> noms = new ArrayAdapter<>(act, android.R.layout.simple_list_item_1);
        scan = new ScanCallback() {
            @Override public void onScanResult(int t, ScanResult r) {
                String n = r.getScanRecord() == null ? null : r.getScanRecord().getDeviceName();
                if (n == null) n = r.getDevice().getName();
                if (n == null || !n.startsWith(prefixe) || trouves.contains(r.getDevice())) return;
                trouves.add(r.getDevice());
                noms.add(n);
                if (liste != null) liste.setTitle("Choisissez votre droïde");
            }
            @Override public void onScanFailed(int e) {
                if (e == SCAN_FAILED_ALREADY_STARTED) return;
                finRecherche();
                echecRecherche("recherche Bluetooth impossible (erreur " + e + ")", "NetworkError");
            }
        };
        liste = new AlertDialog.Builder(act).setTitle("Recherche… Posez le droïde sur son socle pour le réveiller.")
                .setAdapter(noms, (d, i) -> {
                    int id = idRecherche;
                    idRecherche = 0;
                    finRecherche();
                    try {
                        act.repondre(id, new JSONObject().put("id", trouves.get(i).getAddress()).put("name", noms.getItem(i)).toString());
                    } catch (JSONException e) {
                        act.refuser(id, "nom illisible", "NetworkError");
                    }
                })
                .setNegativeButton("Annuler", (d, i) -> d.cancel())
                .setOnCancelListener(d -> { finRecherche(); echecRecherche("recherche annulée", "NotFoundError"); })
                .show();
        s.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scan);
    }

    private void finRecherche() {
        BluetoothLeScanner s = radio == null || scan == null || !radio.isEnabled() ? null : radio.getBluetoothLeScanner();
        if (s != null) s.stopScan(scan);
        scan = null;
        if (liste != null) { AlertDialog l = liste; liste = null; l.dismiss(); }
    }

    /* ---------- connexion ---------- */
    void connecter(int id, String adresse) {
        fermer();
        idConnexion = id;
        gatt = radio.getRemoteDevice(adresse).connectGatt(act, false, new Retour(), BluetoothDevice.TRANSPORT_LE);
        if (gatt == null) { idConnexion = 0; act.refuser(id, "connexion refusée par le téléphone", "NetworkError"); }
    }

    void fermer() {
        finRecherche();
        BluetoothGatt g = gatt;
        gatt = null;
        pret = false;
        if (g != null) { g.disconnect(); g.close(); }
        echouer("liaison fermée");
    }

    private void echouer(String m) {
        int[] ids = {idConnexion, idEcriture, idNotif};
        idConnexion = idEcriture = idNotif = 0;
        for (int i : ids) if (i != 0) act.refuser(i, m, "NetworkError");
    }

    private BluetoothGattCharacteristic trouver(String uuid) {
        if (gatt != null && pret) for (BluetoothGattService s : gatt.getServices()) {
            BluetoothGattCharacteristic c = s.getCharacteristic(UUID.fromString(uuid));
            if (c != null) return c;
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    void ecrire(int id, String uuid, String hex) {
        BluetoothGattCharacteristic c = trouver(uuid);
        if (c == null) { act.refuser(id, "commande introuvable sur ce droïde", "NotFoundError"); return; }
        if (idEcriture != 0) act.refuser(idEcriture, "écriture sans réponse", "NetworkError");
        byte[] v = new byte[hex.length() / 2];
        for (int i = 0; i < v.length; i++) v[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        int type = (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        idEcriture = id;
        boolean ok;
        if (Build.VERSION.SDK_INT >= 33) ok = gatt.writeCharacteristic(c, v, type) == BluetoothStatusCodes.SUCCESS;
        else { c.setWriteType(type); c.setValue(v); ok = gatt.writeCharacteristic(c); }
        if (!ok) { idEcriture = 0; act.refuser(id, "écriture refusée", "NetworkError"); }
    }

    @SuppressWarnings("deprecation")
    void notifier(int id, String uuid) {
        BluetoothGattCharacteristic c = trouver(uuid);
        if (c == null || !gatt.setCharacteristicNotification(c, true)) {
            act.refuser(id, "réponses du droïde indisponibles", "NotFoundError");
            return;
        }
        BluetoothGattDescriptor d = c.getDescriptor(CCCD);
        if (d == null) { act.repondre(id, null); return; }
        byte[] v = (c.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                ? BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE : BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
        idNotif = id;
        boolean ok;
        if (Build.VERSION.SDK_INT >= 33) ok = gatt.writeDescriptor(d, v) == BluetoothStatusCodes.SUCCESS;
        else { d.setValue(v); ok = gatt.writeDescriptor(d); }
        if (!ok) { idNotif = 0; act.refuser(id, "abonnement refusé", "NetworkError"); }
    }

    private class Retour extends BluetoothGattCallback {
        /** Ignore les réponses tardives d'une liaison déjà fermée. */
        private void ici(BluetoothGatt g, Runnable r) { fil.post(() -> { if (g == gatt) r.run(); }); }

        private void finir(int id, int statut) {
            if (id == 0) return;
            if (statut == BluetoothGatt.GATT_SUCCESS) act.repondre(id, null);
            else act.refuser(id, "erreur Bluetooth " + statut, "NetworkError");
        }

        @Override public void onConnectionStateChange(BluetoothGatt g, int statut, int etat) {
            ici(g, () -> {
                if (etat == BluetoothProfile.STATE_CONNECTED && statut == BluetoothGatt.GATT_SUCCESS) {
                    fil.postDelayed(() -> { if (g == gatt && !g.discoverServices()) fermer(); }, 300);
                } else if (etat == BluetoothProfile.STATE_DISCONNECTED || statut != BluetoothGatt.GATT_SUCCESS) {
                    boolean etait = pret;
                    gatt = null;
                    pret = false;
                    g.close();
                    echouer("connexion perdue (code " + statut + ")");
                    if (etait) act.js("__pont.coupure()");
                }
            });
        }

        @Override public void onServicesDiscovered(BluetoothGatt g, int statut) {
            ici(g, () -> {
                if (statut != BluetoothGatt.GATT_SUCCESS) { fermer(); return; }
                pret = true;
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
                int id = idConnexion;
                idConnexion = 0;
                finir(id, statut);
            });
        }

        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int statut) {
            ici(g, () -> { int id = idEcriture; idEcriture = 0; finir(id, statut); });
        }

        @Override public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int statut) {
            ici(g, () -> { int id = idNotif; idNotif = 0; finir(id, statut); });
        }

        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c, byte[] v) { recu(c, v); }

        @SuppressWarnings("deprecation")
        @Override public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic c) {
            if (Build.VERSION.SDK_INT < 33) recu(c, c.getValue().clone());
        }

        private void recu(BluetoothGattCharacteristic c, byte[] v) {
            StringBuilder h = new StringBuilder();
            for (byte b : v) h.append(String.format(Locale.ROOT, "%02x", b));
            act.js("__pont.notif('" + c.getUuid() + "','" + h + "')");
        }
    }
}
