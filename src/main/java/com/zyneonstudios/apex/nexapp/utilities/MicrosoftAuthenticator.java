package com.zyneonstudios.apex.nexapp.utilities;

import com.google.gson.JsonArray;
import com.starxg.keytar.Keytar;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import fr.theshark34.openlauncherlib.minecraft.AuthInfos;
import live.nerotv.zyneon.auth.ZyneonAuth;

import java.util.*;

public class MicrosoftAuthenticator {

    private static volatile AuthInfos authInfos = null;
    private static ArrayList<String> authenticatedUUIDs = new ArrayList<>();

    public static synchronized boolean startLogin(boolean save) {
        showOverlay(false);

        boolean success = false;
        try {
            setAuthInfos(ZyneonAuth.getAuthInfos(), save);
            success = true;
        } catch (Exception exception) {
            NEXApplication.getLogger().printErr("NEX","AUTHENTICATION","Couldn't fetch the Microsoft token.",exception.getMessage(), exception.getStackTrace());
        }

        refreshBrowser();
        return success;
    }

    public static synchronized boolean refresh(String token, boolean save) {
        showOverlay(true);

        boolean success = false;
        try {
            setAuthInfos(ZyneonAuth.getAuthInfos(token), save);
            success = true;
        } catch (Exception exception) {
            NEXApplication.getLogger().printErr("NEX","AUTHENTICATION","Couldn't refresh the Microsoft token.",exception.getMessage(), exception.getStackTrace());
        }

        refreshBrowser();
        var app = NEXApplication.getInstance();
        if (success && app.getApplicationFrame() != null) {
            app.getApplicationFrame().executeJavaScript("window.minecraftLoginFinished?.(true,"
                    + app.getFastGson().toJson(getUsername()) + ");");
        }
        return success;
    }

    private static void setAuthInfos(HashMap<ZyneonAuth.AuthInfo, String> authData, boolean save) {
        if (authData == null || authData.get(ZyneonAuth.AuthInfo.UUID) == null || authData.get(ZyneonAuth.AuthInfo.ACCESS_TOKEN) == null) throw new IllegalStateException("Sign-in did not finish");
        authInfos = new AuthInfos(authData.get(ZyneonAuth.AuthInfo.USERNAME), authData.get(ZyneonAuth.AuthInfo.ACCESS_TOKEN), authData.get(ZyneonAuth.AuthInfo.UUID));
        NEXApplication.setAuthInfos(authInfos);
        if(save) {
            save(authData);
        }
    }

    private static void save(HashMap<ZyneonAuth.AuthInfo, String> authData) {
        try {
            String UUID = Base64.getEncoder().encodeToString(authData.get(ZyneonAuth.AuthInfo.UUID).getBytes());
            String token = Base64.getEncoder().encodeToString(authData.get(ZyneonAuth.AuthInfo.REFRESH_TOKEN).getBytes());
            Keytar.getInstance().setPassword("ZNA||01||00",UUID+"_0",token);
            Keytar.getInstance().setPassword("ZNA||00||00","0",UUID);
            NEXApplication.getInstance().getData().ensure("data.authentication.uuids",new JsonArray());
            if(!authenticatedUUIDs.contains(UUID)) {
                authenticatedUUIDs.add(UUID);
            }
            NEXApplication.getInstance().getData().set("data.authentication.uuids",authenticatedUUIDs);
            NEXApplication.getInstance().getData().set("data.authentication.names."+UUID,Base64.getEncoder().encodeToString(getUsername().getBytes()));
        } catch (Exception e) {
            NEXApplication.getLogger().printErr("NEX","AUTHENTICATION","Couldn't save credentials.",e.getMessage(), e.getStackTrace());
        }
    }

    public static synchronized void logout() {
        if (authInfos != null) logout(authInfos.getUuid());
    }

    public static synchronized void logout(String decryptedUUID) {
        showOverlay(true);
        try {
            String encryptedUUID = Base64.getEncoder().encodeToString(decryptedUUID.getBytes());
            if (authenticatedUUIDs.contains(encryptedUUID)) {
                if (encryptedUUID.equals(Keytar.getInstance().getPassword("ZNA||00||00","0")))
                    Keytar.getInstance().deletePassword("ZNA||00||00","0");
                Keytar.getInstance().deletePassword("ZNA||01||00",encryptedUUID+"_0");
            }
            NEXApplication.getInstance().getData().ensure("data.authentication.uuids",new JsonArray());
            if(authenticatedUUIDs.contains(encryptedUUID)) {
                authenticatedUUIDs.remove(encryptedUUID);
                NEXApplication.getInstance().getData().set("data.authentication.uuids",authenticatedUUIDs);
            }
            NEXApplication.getInstance().getData().delete("data.authentication.names."+encryptedUUID);
        } catch (Exception e) {
            throw new IllegalStateException("Could not remove the saved account", e);
        }

        if(Objects.equals(getUUID(), decryptedUUID)) {
            authInfos = null;
            NEXApplication.setAuthInfos(null);
        }

        refreshBrowser();

        if(authInfos == null) {
            if (!authenticatedUUIDs.isEmpty()) {
                try {
                    refresh(new String(Base64.getDecoder().decode(Keytar.getInstance().getPassword("ZNA||01||00", authenticatedUUIDs.getFirst() + "_0"))), true);
                } catch (Exception e) {
                    NEXApplication.getLogger().printErr("NEX", "AUTHENTICATION", "Couldn't refresh the Microsoft token.", e.getMessage(), e.getStackTrace());
                }
            }
        }
    }

    public static String getUUID() {
        AuthInfos current = authInfos;
        return current == null ? null : current.getUuid();
    }

    public static String getUsername() {
        AuthInfos current = authInfos;
        return current == null ? null : current.getUsername();
    }

    public static boolean isLoggedIn() {
        return authInfos != null;
    }

    public record Account(String uuid, String name, boolean active) {}

    public static synchronized List<Account> accounts() {
        var accounts = new ArrayList<Account>();
        for (String id : getDecryptedAuthenticatedUUIDs()) {
            accounts.add(new Account(id, Objects.requireNonNullElse(getDecryptedAuthenticatedUsername(id), id), id.equals(getUUID())));
        }
        if (isLoggedIn() && accounts.stream().noneMatch(Account::active)) accounts.add(new Account(getUUID(), getUsername(), true));
        return accounts;
    }

    public static synchronized boolean select(String uuid) throws com.starxg.keytar.KeytarException {
        if (Objects.equals(uuid, getUUID())) return true;
        String key = Base64.getEncoder().encodeToString(uuid.getBytes());
        if (!authenticatedUUIDs.contains(key)) return false;
        String token = Keytar.getInstance().getPassword("ZNA||01||00", key + "_0");
        return token != null && refresh(new String(Base64.getDecoder().decode(token)), true);
    }

    public static synchronized void restore() throws com.starxg.keytar.KeytarException {
        String key = Keytar.getInstance().getPassword("ZNA||00||00", "0");
        if (key != null && !isLoggedIn()) select(new String(Base64.getDecoder().decode(key)));
    }

    public static synchronized void init() {
        NEXApplication.getInstance().getData().ensure("data.authentication.uuids",new JsonArray());
        Object ids = NEXApplication.getInstance().getData().get("data.authentication.uuids");
        authenticatedUUIDs = new ArrayList<>();
        if (ids instanceof List<?> saved) for (Object encoded : saved) {
            if (encoded instanceof String key && !key.isBlank()) {
                try { Base64.getDecoder().decode(key); authenticatedUUIDs.add(key); }
                catch (IllegalArgumentException ignored) { /* Skip unreadable legacy entries. */ }
            }
        }
    }

    public static List<String> getAuthenticatedUUIDs() {
        return List.copyOf(authenticatedUUIDs);
    }

    public static String getAuthenticatedUsername(String UUID) {
        if(authenticatedUUIDs.contains(UUID)) {
            return NEXApplication.getInstance().getData().getString("data.authentication.names."+UUID);
        }
        return null;
    }

    public static List<String> getDecryptedAuthenticatedUUIDs() {
        ArrayList<String> decryptedUUIDs = new ArrayList<>();
        for(String s:authenticatedUUIDs) {
            decryptedUUIDs.add(new String(Base64.getDecoder().decode(s)));
        }
        return decryptedUUIDs;
    }

    public static String getDecryptedAuthenticatedUsername(String UUID) {
        String name = null;
        if(authenticatedUUIDs.contains(UUID)) {
            name = NEXApplication.getInstance().getData().getString("data.authentication.names."+UUID);
        } else if(authenticatedUUIDs.contains(Base64.getEncoder().encodeToString(UUID.getBytes()))) {
            UUID = Base64.getEncoder().encodeToString(UUID.getBytes());
            name = NEXApplication.getInstance().getData().getString("data.authentication.names."+UUID);
        }
        if (name == null) return null;
        try { return new String(Base64.getDecoder().decode(name)); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private static void refreshBrowser() {
        if(NEXApplication.getInstance().getApplicationFrame() != null) {
            if(NEXApplication.getInstance().getApplicationFrame().getURL().contains("page=settings")) {
                NEXApplication.getInstance().getApplicationFrame().loadURL(NEXApplication.getInstance().getBaseUrl()+"?page=settings.html&st=account-settings&app=true");
            } else if(NEXApplication.getInstance().getApplicationFrame().getURL().contains("page=library")|| NEXApplication.getInstance().getApplicationFrame().getURL().contains("page=login")) {
                NEXApplication.getInstance().getApplicationFrame().reload();
            }
        }
    }

    private static void showOverlay(boolean pleaseWait) {
        if(NEXApplication.getInstance().getApplicationFrame()!=null) {
            if(pleaseWait) {
                NEXApplication.getInstance().getApplicationFrame().executeJavaScript("if(document.getElementById('login-overlay')) document.getElementById('login-overlay').innerText = 'Please wait...';");
            }
            NEXApplication.getInstance().getApplicationFrame().executeJavaScript("document.getElementById('login-overlay')?.classList.add('active');");
        }
    }
}