package com.zyneonstudios.apex.nexapp.web;

import com.zyneonstudios.apex.nexapp.utilities.MicrosoftAuthenticator;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountsController {
    public record Account(String uuid, String name) {}
    public record Accounts(Account active, List<Account> accounts, String notice) {}

    @GetMapping
    public Accounts list() {
        synchronized (MicrosoftAuthenticator.class) {
            Account active = MicrosoftAuthenticator.isLoggedIn()
                    ? new Account(MicrosoftAuthenticator.getUUID(), MicrosoftAuthenticator.getUsername()) : null;
            List<Account> accounts = new ArrayList<>();
            if (active != null) accounts.add(active);
            for (String id : MicrosoftAuthenticator.getDecryptedAuthenticatedUUIDs()) {
                if (active == null || !active.uuid().equals(id)) {
                    accounts.add(new Account(id, MicrosoftAuthenticator.getDecryptedAuthenticatedUsername(id)));
                }
            }
            return new Accounts(active, accounts, MicrosoftAuthenticator.getNotice());
        }
    }

    @PostMapping("/login")
    public Accounts login() {
        if (!MicrosoftAuthenticator.startLogin(true)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Microsoft sign-in was cancelled or failed.");
        }
        return list();
    }

    @PostMapping("/{uuid}/activate")
    public Accounts activate(@PathVariable String uuid) {
        if (!MicrosoftAuthenticator.switchAccount(uuid)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The saved session could not be refreshed. Sign in again.");
        }
        return list();
    }

    @DeleteMapping("/{uuid}")
    public Accounts logout(@PathVariable String uuid) {
        if (!MicrosoftAuthenticator.logout(uuid)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Could not remove this account from the system keychain.");
        }
        return list();
    }
}
