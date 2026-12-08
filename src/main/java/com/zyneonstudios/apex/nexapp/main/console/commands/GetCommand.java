package com.zyneonstudios.apex.nexapp.main.console.commands;

import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.main.console.NexusConsoleCommand;


public class GetCommand extends NexusConsoleCommand {

    public GetCommand() {
        super("get");
        addAliases("download","search","install");
    }

    @Override
    public boolean run(String[] args) {
        if(args.length>0) {
            String query = java.net.URLEncoder.encode(String.join(" ", args), java.nio.charset.StandardCharsets.UTF_8);
            var app = NEXApplication.getInstance();
            app.getApplicationFrame().loadURL(app.getBaseUrl() + "search?q=" + query);
            return true;
        }
        NEXApplication.getLogger().err("Syntax error: get <identifier>");
        return false;
    }
}
