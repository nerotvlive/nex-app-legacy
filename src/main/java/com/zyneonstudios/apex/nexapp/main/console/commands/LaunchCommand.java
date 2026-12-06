package com.zyneonstudios.apex.nexapp.main.console.commands;

import com.zyneonstudios.apex.nexapp.main.NEXApplication;
import com.zyneonstudios.apex.nexapp.main.console.NexusConsoleCommand;
import com.zyneonstudios.apex.nexapp.search.zyndex.local.LocalInstance;
import com.zyneonstudios.apex.nexapp.listeners.MinecraftLibrary;

import java.util.Arrays;

public class LaunchCommand extends NexusConsoleCommand {

    public LaunchCommand() {
        super("launch");
        addAliases("start","run","play","l","s","r","p");
    }

    @Override
    public boolean run(String[] args) {
        if(args.length>0) {
            String identifier = Arrays.toString(args).replace("[","").replace("]","").replace(", "," ");
            LocalInstance instance = searchInstance(identifier);
            if(instance != null) {
                Thread.ofPlatform().start(() -> MinecraftLibrary.start(instance.getPath()));
                return true;
            } else {
                NEXApplication.getLogger().err("Instance not found: "+identifier);
            }
        } else {
            NEXApplication.getLogger().err("Syntax error: launch <identifier>");
        }
        System.gc();
        return false;
    }

    public LocalInstance searchInstance(String query) {
        query = query.toLowerCase();
        for(LocalInstance instance : NEXApplication.getInstance().getInstanceManager().getInstances().values()) {
            String title = instance.getInstance().getName().toLowerCase();
            String id = instance.getInstance().getId().toLowerCase();
            String path = instance.getPath().toLowerCase();
            if(title.contains(query) || id.equals(query) || path.equals(query)) {
                return instance;
            }
        }
        return null;
    }
}