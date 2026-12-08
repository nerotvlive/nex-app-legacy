package com.zyneonstudios.apex.nexapp.main.console.commands;

import com.zyneonstudios.apex.nexapp.listeners.AsyncConnectorListener;
import com.zyneonstudios.apex.nexapp.main.console.NexusConsoleCommand;


public class ConnectorCommand extends NexusConsoleCommand {

    public ConnectorCommand() {
        super("connector");
        addAliases("resolve");
    }

    @Override
    public boolean run(String[] args) {
        if(args.length > 0) {
            new AsyncConnectorListener().resolveMessage(String.join(" ", args));
            return true;
        }
        return false;
    }
}
