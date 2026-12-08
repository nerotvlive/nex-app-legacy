package com.zyneonstudios.apex.nexapp.utilities;

import com.google.gson.JsonArray;
import com.starxg.keytar.Keytar;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import fr.theshark34.openlauncherlib.minecraft.AuthInfos;
import live.nerotv.zyneon.auth.ZyneonAuth;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class MicrosoftAuthenticator {

    private static final String ACTIVE_SERVICE = "ZNA||00||00";
    private static final String TOKEN_SERVICE = "ZNA||01||00";
    private static final String IDS = "data.authentication.uuids";
    private static final String NAMES = "data.authentication.names.";
    private static volatile AuthInfos authInfos;
    private static List<String> authenticatedUUIDs;
    private static String notice;

    public static synchronized void init() {
        if (authenticatedUUIDs != null) return;
        var data = NEXApplication.getInstance().getData();
        data.ensure(IDS, new JsonArray());
        authenticatedUUIDs = new ArrayList<>();
        if (data.get(IDS) instanceof List<?> ids) {
            for (Object id : ids) {
                if (id instanceof String value && decode(value) != null) authenticatedUUIDs.add(value);
            }
        }
    }

    public static synchronized void restoreSession() {
        init();
        if (authInfos != null || authenticatedUUIDs.isEmpty()) return;
        try {
            String id = Keytar.getInstance().getPassword(ACTIVE_SERVICE, "0");
            if (authenticatedUUIDs.contains(id) && !switchAccount(decode(id))) {
                notice = "The saved session expired. Sign in again to play.";
            }
        } catch (Exception | LinkageError e) {
            notice = "The saved session could not be restored. Sign in again to play.";
        }
    }

    public static synchronized boolean startLogin(boolean save) {
        try {
            return accept(ZyneonAuth.getAuthInfos(), save);
        } catch (Exception | LinkageError e) {
            return false;
        }
    }

    public static synchronized boolean refresh(String token, boolean save) {
        try {
            return accept(ZyneonAuth.getAuthInfos(token), save);
        } catch (Exception | LinkageError e) {
            return false;
        }
    }

    public static synchronized boolean switchAccount(String uuid) {
        init();
        if (uuid == null || !authenticatedUUIDs.contains(encode(uuid))) return false;
        try {
            String token = decode(Keytar.getInstance().getPassword(TOKEN_SERVICE, encode(uuid) + "_0"));
            return token != null && refresh(token, true);
        } catch (Exception | LinkageError e) {
            return false;
        }
    }

    private static boolean accept(Map<ZyneonAuth.AuthInfo, String> data, boolean save) {
        if (data == null) return false;
        String uuid = data.get(ZyneonAuth.AuthInfo.UUID);
        String username = data.get(ZyneonAuth.AuthInfo.USERNAME);
        String access = data.get(ZyneonAuth.AuthInfo.ACCESS_TOKEN);
        if (uuid == null || uuid.isBlank() || username == null || username.isBlank() || access == null || access.isBlank()) return false;
        init();
        authInfos = new AuthInfos(username, access, uuid);
        NEXApplication.setAuthInfos(authInfos);
        notice = null;
        if (save) {
            try {
                String id = encode(uuid);
                String token = data.get(ZyneonAuth.AuthInfo.REFRESH_TOKEN);
                Keytar.getInstance().setPassword(TOKEN_SERVICE, id + "_0", encode(token));
                Keytar.getInstance().setPassword(ACTIVE_SERVICE, "0", id);
                if (!authenticatedUUIDs.contains(id)) authenticatedUUIDs.add(id);
                var storage = NEXApplication.getInstance().getData();
                storage.set(IDS, authenticatedUUIDs);
                storage.set(NAMES + id, encode(username));
            } catch (Exception | LinkageError e) {
                notice = "Signed in for this session. The account could not be saved to the system keychain.";
            }
        }
        return true;
    }

    public static synchronized void logout() {
        if (authInfos != null) logout(authInfos.getUuid());
    }

    public static synchronized boolean logout(String uuid) {
        init();
        boolean active = Objects.equals(getUUID(), uuid);
        String id = encode(uuid);
        boolean saved = authenticatedUUIDs.contains(id);
        if (!active && !saved) return false;
        if (saved) {
            try {
                if (id.equals(Keytar.getInstance().getPassword(ACTIVE_SERVICE, "0"))) {
                    Keytar.getInstance().deletePassword(ACTIVE_SERVICE, "0");
                }
                Keytar.getInstance().deletePassword(TOKEN_SERVICE, id + "_0");
                authenticatedUUIDs.remove(id);
                var storage = NEXApplication.getInstance().getData();
                storage.set(IDS, authenticatedUUIDs);
                storage.delete(NAMES + id);
            } catch (Exception | LinkageError e) {
                return false;
            }
        }
        notice = null;
        if (active) {
            authInfos = null;
            NEXApplication.setAuthInfos(null);
            if (!authenticatedUUIDs.isEmpty() && !switchAccount(decode(authenticatedUUIDs.getFirst()))) {
                notice = "Signed out. Select another saved account or sign in again.";
            }
        }
        return true;
    }

    public static synchronized String getNotice() { return notice; }
    public static String getUUID() { var info = authInfos; return info == null ? null : info.getUuid(); }
    public static String getUsername() { var info = authInfos; return info == null ? null : info.getUsername(); }
    public static boolean isLoggedIn() { return authInfos != null; }

    public static synchronized List<String> getAuthenticatedUUIDs() {
        init();
        return List.copyOf(authenticatedUUIDs);
    }

    public static synchronized String getAuthenticatedUsername(String id) {
        init();
        return authenticatedUUIDs.contains(id) ? NEXApplication.getInstance().getData().getString(NAMES + id) : null;
    }

    public static synchronized List<String> getDecryptedAuthenticatedUUIDs() {
        return getAuthenticatedUUIDs().stream().map(MicrosoftAuthenticator::decode).toList();
    }

    public static synchronized String getDecryptedAuthenticatedUsername(String uuid) {
        init();
        String id = authenticatedUUIDs.contains(uuid) ? uuid : encode(uuid);
        return Objects.requireNonNullElse(decode(getAuthenticatedUsername(id)), uuid);
    }

    private static String encode(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String value) {
        try {
            return value == null ? null : new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
