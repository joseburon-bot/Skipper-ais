package com.azzura.skipperais;

import android.content.Context;
import android.net.wifi.WifiManager;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

@CapacitorPlugin(name = "NmeaNet")
public class NmeaNetPlugin extends Plugin {
    private volatile int gen = 0;
    private DatagramSocket udp;
    private Socket tcp;
    private WifiManager.MulticastLock lock;

    @PluginMethod
    public void start(PluginCall call) {
        stopAll();
        final String proto = call.getString("proto", "udp");
        final String host = call.getString("host", "");
        final int port = call.getInt("port", 10110);
        final int g = ++gen;
        Thread th = new Thread(() -> {
            if ("tcp".equals(proto)) tcpLoop(g, host, port); else udpLoop(g, host, port);
        });
        th.setDaemon(true);
        th.start();
        call.resolve();
    }

    @PluginMethod
    public void stop(PluginCall call) {
        stopAll();
        call.resolve();
    }

    @Override
    protected void handleOnDestroy() {
        stopAll();
    }

    private synchronized void stopAll() {
        gen++;
        try { if (udp != null) udp.close(); } catch (Exception e) { }
        try { if (tcp != null) tcp.close(); } catch (Exception e) { }
        udp = null;
        tcp = null;
        try { if (lock != null && lock.isHeld()) lock.release(); } catch (Exception e) { }
        lock = null;
    }

    private void emitState(String s) {
        JSObject o = new JSObject();
        o.put("state", s);
        notifyListeners("state", o);
    }

    private void emitError(String m) {
        JSObject o = new JSObject();
        o.put("message", m == null ? "Erreur réseau" : m);
        notifyListeners("error", o);
    }

    private void emitData(String t, boolean whole) {
        JSObject o = new JSObject();
        o.put("text", t);
        o.put("whole", whole);
        notifyListeners("data", o);
    }

    private void udpLoop(int g, String host, int port) {
        DatagramSocket s = null;
        try {
            WifiManager wm = (WifiManager) getContext().getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                lock = wm.createMulticastLock("skipper-nmea");
                lock.setReferenceCounted(false);
                lock.acquire();
            }
            s = new DatagramSocket(null);
            s.setReuseAddress(true);
            s.setBroadcast(true);
            s.bind(new InetSocketAddress(port));
            s.setSoTimeout(1000);
            synchronized (this) { udp = s; }
            InetAddress target = (host == null || host.isEmpty()) ? null : InetAddress.getByName(host);
            emitState("open");
            byte[] b = new byte[2048];
            DatagramPacket p = new DatagramPacket(b, b.length);
            long lastHello = 0;
            while (g == gen) {
                long now = System.currentTimeMillis();
                if (target != null && now - lastHello > 10000) {
                    byte[] h = "\r\n".getBytes(StandardCharsets.US_ASCII);
                    s.send(new DatagramPacket(h, h.length, target, port));
                    lastHello = now;
                }
                p.setLength(b.length);
                try {
                    s.receive(p);
                    emitData(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8), true);
                } catch (SocketTimeoutException e) { }
            }
        } catch (Exception e) {
            if (g == gen) emitError("UDP : " + e.getMessage());
        } finally {
            try { if (s != null) s.close(); } catch (Exception e) { }
        }
    }

    private void tcpLoop(int g, String host, int port) {
        Socket s = null;
        try {
            s = new Socket();
            s.connect(new InetSocketAddress(host, port), 5000);
            s.setSoTimeout(1000);
            s.setKeepAlive(true);
            synchronized (this) { tcp = s; }
            emitState("open");
            InputStream in = s.getInputStream();
            byte[] b = new byte[2048];
            while (g == gen) {
                try {
                    int n = in.read(b);
                    if (n < 0) throw new Exception("connexion fermée par le boîtier");
                    emitData(new String(b, 0, n, StandardCharsets.UTF_8), false);
                } catch (SocketTimeoutException e) { }
            }
        } catch (Exception e) {
            if (g == gen) emitError("TCP : " + e.getMessage());
        } finally {
            try { if (s != null) s.close(); } catch (Exception e) { }
        }
    }
}
