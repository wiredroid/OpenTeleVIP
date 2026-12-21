package com.my.televip.utils;

import android.content.SharedPreferences;

import com.my.televip.virtuals.messenger.MessagesController;

import java.net.Authenticator;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;

/**
 * Resolves Telegram's configured SOCKS5 proxy (Settings -> Data and Storage -> Proxy) so
 * OpenTeleVIP's optional network calls (remote ad list, update check) can route through it.
 */
public final class ProxyHelper {

    private ProxyHelper() {
    }

    public static Proxy telegramProxy() {
        try {
            SharedPreferences prefs = MessagesController.getGlobalMainSettings();
            if (prefs == null || !prefs.getBoolean("proxy_enabled", false)) return Proxy.NO_PROXY;
            String host = prefs.getString("proxy_ip", "");
            int port = prefs.getInt("proxy_port", 0);
            if (host == null || host.isEmpty() || port <= 0 || port > 65535) return Proxy.NO_PROXY;
            String user = prefs.getString("proxy_user", "");
            String pass = prefs.getString("proxy_pass", "");
            if (user != null && !user.isEmpty()) {
                final String u = user;
                final String p = pass == null ? "" : pass;
                Authenticator.setDefault(new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(u, p.toCharArray());
                    }
                });
            }
            return new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(host, port));
        } catch (Throwable ignored) {
            return Proxy.NO_PROXY;
        }
    }
}
