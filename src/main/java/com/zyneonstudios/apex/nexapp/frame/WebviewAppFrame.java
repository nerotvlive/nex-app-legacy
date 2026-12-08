package com.zyneonstudios.apex.nexapp.frame;

import com.zyneonstudios.apex.nexapp.Main;
import com.zyneonstudios.apex.nexapp.listeners.AsyncConnectorListener;
import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import io.avaje.webview.Webview;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public class WebviewAppFrame implements AppFrame {

    private final AsyncConnectorListener connectorListener = new AsyncConnectorListener();
    private Webview webview;
    private volatile String url;

    public WebviewAppFrame(String url) throws Exception {
        this.url = url;
        var ready = new CompletableFuture<Void>();
        Thread.ofPlatform().name("nex-webview").start(() -> {
            try {
                webview = Webview.builder().title("NEX App").minSize(1024, 576)
                        .width(1280).height(720).enableDeveloperTools(Main.getLogger().isDebugging())
                        .borderless(true, true).transparent(true).build();
                initWindowControls();
                initBindings();
                initIcon();
                webview.navigate(url);
                ready.complete(null);
                webview.run();
                NEXApplication.stop(0);
            } catch (Throwable ex) {
                if (!ready.completeExceptionally(ex)) Main.getLogger().err("Native webview stopped: " + ex);
            }
        });
        ready.get();
    }

    private String argument(String args) {
        return com.google.gson.JsonParser.parseString(args).getAsJsonArray().get(0).getAsString();
    }

    private void initIcon() {
        try {
            var iconStream = getClass().getResourceAsStream("/icon.ico");
            if (iconStream != null) {
                Path tempIcon = Files.createTempFile("icon", ".ico");
                tempIcon.toFile().deleteOnExit();
                try (iconStream) {
                    Files.copy(iconStream, tempIcon, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                this.webview.setIcon(tempIcon);
            }
        } catch (IOException e) {
            if(System.getProperty("os.name").toLowerCase().contains("windows")) {
                System.err.println("Failed to load icon: " + e.getMessage());
            }
        }
    }

    private void initWindowControls() {
        if (NEXApplication.getInstance().usesCustomUi()) {
            webview.bind("resolve", args -> {
                String message = argument(args);
                CompletableFuture.runAsync(() -> connectorListener.resolveMessage(message));
                return null;
            });
        }

        this.webview.bind("startWindowDrag", (s) -> {
            this.webview.startWindowDrag();
            return null;
        });

        this.webview.bind("closeWindow", (s) -> {
            close();
            return null;
        });

        this.webview.bind("minimizeWindow", (s) -> {
            minimize();
            return null;
        });

        this.webview.bind("unminimizeWindow", (s) -> {
            unminimize();
            return null;
        });

        this.webview.bind("toggleMinimizeWindow", (s) -> {
            if(isMinimized()) {
                setVisible(true);
            } else {
                minimize();
            }
            return null;
        });

        this.webview.bind("maximizeWindow", (s) -> {
            maximize();
            return null;
        });

        this.webview.bind("unmaximizeWindow", (s) -> {
            unmaximize();
            return null;
        });

        this.webview.bind("toggleMaximizeWindow", (s) -> {
            if(isMaximized()) {
                unmaximize();
            } else {
                maximize();
            }
            return null;
        });

        this.webview.bind("hideWindow", (s) -> {
            hide();
            return null;
        });

        this.webview.bind("showWindow", (s) -> {
            setVisible(true);
            return null;
        });

        this.webview.bind("toggleHideWindow", (s) -> {
            if(isHidden()) {
                setVisible(true);
            } else {
                hide();
            }
            return null;
        });

        this.webview.bind("reloadWindow", (s) -> {
            reload();
            return null;
        });
    }

    private void initBindings() {
        webview.bind("getUrl", args -> {
            String location = argument(args);
            if (com.zyneonstudios.apex.nexapp.web.RootController.isAllowedRequest(location)) url = location;
            return null;
        });
        webview.bind("openUrl", args -> {
            try {
                var uri = com.zyneonstudios.apex.nexapp.web.WindowController.externalLink(argument(args));
                Thread.startVirtualThread(() -> {
                    try {
                        java.awt.Desktop.getDesktop().browse(uri);
                    } catch (Exception ex) {
                        Main.getLogger().err("Could not open link: " + ex.getMessage());
                    }
                });
            } catch (IllegalArgumentException ex) {
                Main.getLogger().err("Invalid external link");
            }
            return null;
        });
    }

    @Override
    public String getURL() {
        return url;
    }

    @Override
    public boolean isVisible() {
        return !isMinimized() && !isHidden();
    }

    @Override
    public boolean isMinimized() {
        return webview.isMinimized();
    }

    @Override
    public boolean isMaximized() {
        return webview.isMaximized();
    }

    @Override
    public boolean isHidden() {
        return webview.isHidden();
    }

    @Override
    public void rescale() {
        //no
    }

    @Override
    public void loadURL(String url) {
        this.url = url;
        webview.navigate(this.url);
    }

    @Override
    public void setVisible(boolean visible) {
        if(visible) {
            show();
            unminimize();
        } else {
            hide();
        }
    }

    @Override
    public void executeJavaScript(String... scripts) {
        for(String script : scripts) {
            webview.eval(script);
        }
    }

    @Override
    public void reload() {
        webview.navigate(this.url);
    }

    @Override
    public void minimize() {
        webview.minimizeWindow();
    }

    @Override
    public void unminimize() {
        webview.unminimizeWindow();
    }

    @Override
    public void maximize() {
        webview.maximizeWindow();
    }

    @Override
    public void unmaximize() {
        webview.unmaximizeWindow();
    }

    @Override
    public void hide() {
        webview.hideWindow();
    }

    @Override
    public void show() {
        webview.showWindow();
    }

    @Override
    public void close() {
        webview.close();
    }
}