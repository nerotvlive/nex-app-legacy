function drawMinecraftGroups() {
    const field = document.getElementById("mc-filter");
    const mode = localStorage.getItem("minecraft.grouping") || "all";
    document.getElementById("mc-group").value = mode;
    const query = field.value.trim().toLocaleLowerCase();
    document.querySelectorAll("[data-minecraft-group]").forEach(node => node.remove());
    const groups = new Map();
    for (const entry of minecraftEntries.values()) {
        const tags = entry.tags || [];
        if (![entry.name, entry.version, entry.loader, ...tags].join(" ").toLocaleLowerCase().includes(query)) continue;
        const label = mode === "tags" ? tags[0] || languageText("Ohne Tag","Untagged") : minecraftText.instances;
        if (!groups.has(label)) {
            const id = "minecraft-instances" + (groups.size || "");
            addGroup(label, id);
            document.getElementById(id).dataset.minecraftGroup = "";
            groups.set(label, id);
        }
        const select = () => selectMinecraft(entry);
        const id = "mc-" + entry.path;
        addGroupEntry(groups.get(label), entry.name, id, entry.icon, select, () => { select(); launchMinecraft(); });
        document.getElementById(id).oncontextmenu = event => {
            event.preventDefault();
            select();
            const {dialog,body,status} = desktopDialog(entry.name);
            body.append(uiButton(languageText("Starten","Launch"),() => { dialog.close(); launchMinecraft(); },"bx-rocket"),
                uiButton(languageText("Pfad kopieren","Copy path"),() => navigator.clipboard.writeText(entry.path).then(()=>dialog.close()).catch(e=>status.textContent=e.message),"bx-copy"),
                uiButton(languageText("Ordner öffnen","Open folder"),() => desktopRequest("instance.folder",{path:entry.path}).then(()=>dialog.close()).catch(e=>status.textContent=e.message),"bx-folder-open"));
        };
    }
    if (!groups.size && minecraftEntries.size) {
        addGroup(languageText("Keine passenden Instanzen","No matching instances"), "minecraft-instances");
        document.getElementById("minecraft-instances").dataset.minecraftGroup = "";
    }
    if (selectedMinecraft) highlight("mc-" + selectedMinecraft.path);
}

function setMinecraftGrouping(value) {
    localStorage.setItem("minecraft.grouping", value);
    drawMinecraftGroups();
}

function toggleLibraryOverview() {
    if (moduleId !== "minecraft") return;
    const box = document.getElementById("library-overview");
    if (box.style.display === "block") {
        if (selectedMinecraft) selectMinecraft(selectedMinecraft);
        return;
    }
    box.querySelectorAll("[data-local-card]").forEach(node => node.remove());
    for (const entry of minecraftEntries.values()) {
        const card = document.getElementById("result-template").cloneNode(true);
        card.removeAttribute("id");
        card.querySelectorAll("[id]").forEach(node => node.removeAttribute("id"));
        card.dataset.localCard = "";
        card.style.display = "block";
        card.querySelector(".result-title").textContent = entry.name;
        const img = card.querySelector("img");
        if (entry.icon) img.src = entry.icon; else img.hidden = true;
        card.tabIndex = 0;
        card.setAttribute("role","button");
        card.onclick = () => selectMinecraft(entry);
        card.onkeydown = event => { if (["Enter"," "].includes(event.key)) card.click(); };
        box.append(card);
    }
    setTitle(null, minecraftText.instances);
    box.classList.add("active");
    box.style.display = "block";
    document.getElementById("library-view").style.display = "none";
}

async function showMinecraftAccounts() {
    if (document.querySelector(".account-dialog[open]")) return;
    const {dialog, body, status} = desktopDialog(languageText("Microsoft-Konten", "Microsoft accounts"));
    dialog.classList.add("account-dialog");
    let busy = false;
    async function run(action, uuid) {
        if (busy) return;
        busy = true;
        body.querySelectorAll("button").forEach(button => button.disabled = true);
        status.textContent = languageText("Bitte warten …", "Please wait…");
        try {
            const accounts = await desktopRequest("accounts." + action, {uuid});
            const active = accounts.find(account => account.active);
            signedIn = Boolean(active);
            accountName = active?.name;
            loginState = "login";
            updateMinecraftAccount();
            updateMinecraftButton();
            draw(accounts);
            status.textContent = "";
        } catch (error) {
            status.textContent = error.message;
            body.querySelectorAll("button").forEach(button => button.disabled = false);
            if (!body.children.length) body.append(uiButton(languageText("Erneut versuchen","Retry"), () => run("list")));
        } finally { busy = false; }
    }
    function draw(accounts) {
        body.replaceChildren();
        for (const account of accounts) {
            const row = uiElement("div",null,"desktop-row");
            const name = uiElement("div", account.name, "row-name");
            const uuid = uiButton(account.uuid, () => navigator.clipboard.writeText(account.uuid)
                .then(() => status.textContent=languageText("UUID kopiert","UUID copied")).catch(e=>status.textContent=e.message));
            uuid.classList.add("account-uuid");
            uuid.title = languageText("UUID kopieren","Copy UUID");
            name.append(uuid);
            row.append(name);
            if (account.active) row.append(uiElement("strong", languageText("Aktiv","Active")));
            else row.append(uiButton(languageText("Wechseln","Switch"), () => run("select",account.uuid)));
            row.append(uiButton(languageText("Abmelden","Sign out"), () => {
                if (window.confirm(languageText("Dieses Konto abmelden?","Sign out this account?") + " " + account.name)) run("remove",account.uuid);
            }));
            body.append(row);
        }
        const add = uiButton(languageText("Microsoft-Konto hinzufügen","Add Microsoft account"), () => run("add"),"bx-plus");
        add.classList.add("primary");
        body.append(add);
    }
    await run("list");
}

const instanceFields = [
    ["memory", "Arbeitsspeicher (MiB)", "Memory (MiB)", "number"], ["width", "Fensterbreite", "Window width", "number"],
    ["height", "Fensterhöhe", "Window height", "number"], ["fullscreen", "Vollbild", "Fullscreen", "checkbox"],
    ["javaMajor", "Java-Version", "Java version", "select"], ["jvmArgs", "JVM-Argumente", "JVM arguments", "list"],
    ["envArgs", "Spielargumente", "Game arguments", "list"], ["preLaunchCommands", "Befehle vor dem Start", "Pre-launch commands", "list"],
    ["onLaunchCommands", "Befehle beim Start", "On-launch commands", "list"], ["onExitCommands", "Befehle beim Beenden", "On-exit commands", "list"]
];

function instanceSettings(data, path, body, status, dialog) {
    const form = uiElement("form");
    const fields = uiElement("fieldset");
    const inputs = new Map();
    for (const [key, de, en, kind] of instanceFields) {
        const row = uiElement("div", null, "override-field");
        const label = uiElement("label", languageText(de,en));
        const control = uiElement(kind === "list" ? "textarea" : kind === "select" ? "select" : "input");
        control.id = "instance-" + key;
        control.name = key;
        if (kind === "select") {
            for (const option of ["auto","8","17","21","25"]) control.add(new Option(option === "auto" ? languageText("Automatisch","Automatic")+" · Java "+data.defaultJava : option,option));
        } else if (kind !== "list") control.type = kind;
        if (kind === "number") { control.min = key === "memory" ? "512" : "1"; control.required = true; }
        label.htmlFor = control.id;
        const inherit = uiElement("label");
        const toggle = uiElement("input"); toggle.type = "checkbox"; toggle.checked = !Object.hasOwn(data.overrides,key);
        inherit.append(document.createTextNode(languageText("Standard verwenden","Use default")),toggle);
        let explicit = data.overrides[key] ?? data.defaults[key];
        function read() {
            if (kind === "checkbox") return control.checked;
            if (kind === "list") return control.value.split(/\r?\n/).filter(v => v.trim().length);
            return kind === "number" ? Number(control.value) : control.value;
        }
        function render() {
            control.disabled = toggle.checked;
            let value = toggle.checked ? data.defaults[key] : explicit;
            if (kind === "checkbox") control.checked = value;
            else control.value = Array.isArray(value) ? value.join("\n") : value;
            if (kind === "select") {
                control.options[0].disabled = !toggle.checked;
                if (!toggle.checked && value === "auto") control.value = data.defaultJava;
            }
        }
        toggle.onchange = () => { if (toggle.checked) explicit = read(); render(); };
        render();
        row.append(label, control, inherit);
        fields.append(row); inputs.set(key,{toggle,read});
    }
    const versionLabel = uiElement("label",languageText("Minecraft-Version","Minecraft version"));
    const mc = uiElement("input"); mc.value = data.minecraft; mc.required = true; versionLabel.append(mc);
    const loaderLabel = uiElement("label","Modloader"); const loader = uiElement("select");
    for (const type of ["vanilla","fabric","forge","neoforge","quilt"]) loader.add(new Option(type,type));
    loader.value = data.loader; loaderLabel.append(loader);
    const verLabel = uiElement("label",languageText("Modloader-Version","Modloader version"));
    const ver = uiElement("input"); ver.value = data.loaderVersion; verLabel.append(ver);
    loader.onchange = () => { ver.disabled = loader.value === "vanilla"; ver.required = !ver.disabled; }; loader.onchange();
    const save = uiElement("button",languageText("Speichern","Save"),"primary"); save.type = "submit";
    fields.prepend(versionLabel,loaderLabel,verLabel);
    fields.append(save); form.append(fields); body.append(form);
    form.onsubmit = async event => {
        event.preventDefault();
        const overrides = {};
        for (const [key,{toggle,read}] of inputs) if (!toggle.checked) overrides[key] = read();
        const game = {minecraft:mc.value.trim(),loader:loader.value,loaderVersion:ver.value.trim()};
        const changed = game.minecraft !== data.minecraft || game.loader !== data.loader || (game.loader !== "vanilla" && game.loaderVersion !== data.loaderVersion);
        fields.disabled = true;
        try {
            await desktopRequest("instance.save",{path,overrides, ...(changed ? {game} : {})});
            dialog.close(); minecraftRequest("library");
        } catch (error) { status.textContent = error.message; }
        finally { fields.disabled = false; }
    };
}

function instanceContents(data, body) {
    const type = uiElement("select");
    for (const [id,label] of [["mods","Mods"],["saves",languageText("Welten","Worlds")],["servers","Server"],
        ["resourcepacks",languageText("Ressourcenpakete","Resource packs")],["shaderpacks","Shader"]]) type.add(new Option(label,id));
    type.setAttribute("aria-label",languageText("Inhaltstyp","Content type"));
    const search = uiElement("input"); search.type = "search"; search.placeholder = languageText("Inhalte filtern","Filter contents");
    const list = uiElement("div");
    function draw() {
        const query = search.value.toLocaleLowerCase();
        list.replaceChildren();
        for (const item of data.contents.filter(i => i.group === type.value && (i.name+" "+i.detail).toLocaleLowerCase().includes(query))) {
            const row = uiElement("div",null,"desktop-row");
            const name = uiElement("div",item.name,"row-name"); name.append(uiElement("small",item.detail)); row.append(name); list.append(row);
        }
        if (!list.children.length) list.append(uiElement("p",languageText("Keine Einträge","No entries")));
    }
    type.onchange = search.oninput = draw;
    body.append(type,search,list); draw();
}

async function showInstanceDetails(initial) {
    const entry = selectedMinecraft;
    if (!entry) return;
    const {dialog,body,status} = desktopDialog(entry.name);
    status.textContent = languageText("Wird geladen …","Loading…");
    const path = entry.path;
    try {
        const data = await desktopRequest("instance.details",{path});
        if (!dialog.open) return;
        status.textContent = "";
        const tabs = uiElement("nav",null,"tabs");
        const pane = uiElement("div",null,"dialog-body");
        const buttons = new Map();
        async function action(name) {
            if (name === "delete" && !confirm(languageText("Diese Instanz mit allen Spielständen dauerhaft löschen?","Permanently delete this instance and all its worlds?") + "\n" + path)) return;
            try {
                status.textContent = languageText("Bitte warten …","Please wait…");
                const result = await desktopRequest("instance."+name,{path});
                if (name === "delete") { dialog.close(); minecraftRequest("library"); }
                else if (name === "update") { status.textContent = result ? languageText("Aktualisiert","Updated") : languageText("Aktuell","Up to date"); minecraftRequest("library"); }
                else status.textContent = "";
            } catch (error) { status.textContent = error.message; }
        }
        function show(tab) {
            pane.replaceChildren(); status.textContent = "";
            for (const [id,b] of buttons) b.setAttribute("aria-pressed",String(id === tab));
            if (tab === "settings") instanceSettings(data,path,pane,status,dialog);
            else if (tab === "contents") instanceContents(data,pane);
            else {
                pane.append(uiElement("p",[data.id,data.version].filter(Boolean).join(" · ")),uiElement("p",path));
                const tools = uiElement("div",null,"desktop-actions");
                tools.append(uiButton(languageText("Ordner öffnen","Open folder"),() => action("folder"),"bx-folder-open"),
                    uiButton(languageText("Pfad kopieren","Copy path"),() => navigator.clipboard.writeText(path).catch(e => status.textContent = e.message),"bx-copy"));
                if (data.updatable) tools.append(uiButton(languageText("Nach Updates suchen","Check for updates"),() => action("update"),"bx-refresh"));
                tools.append(uiButton(languageText("Instanz löschen","Delete instance"),() => action("delete"),"bx-trash"));
                pane.append(tools);
                const about = uiElement("div",null,"detail-about");
                for (const line of (data.about || entry.summary || "").split(/\r?\n/)) {
                    const heading = /^\s*#{1,6}\s+/.exec(line);
                    const row = uiElement(heading ? "h3" : "p");
                    (heading ? line.slice(heading[0].length) : line).split(/(\*\*[^*]+\*\*)/).forEach(part => row.append(
                        part.startsWith("**") && part.endsWith("**") ? uiElement("strong",part.slice(2,-2)) : document.createTextNode(part)));
                    about.append(row);
                }
                pane.append(about);
            }
        }
        for (const [id,label] of [["about",languageText("Übersicht","Overview")],["contents",languageText("Inhalte","Contents")],["settings",languageText("Einstellungen","Settings")]]) {
            const b = uiButton(label,() => show(id)); tabs.append(b); buttons.set(id,b);
        }
        body.append(tabs,pane); show(initial);
    } catch (error) { status.textContent = error.message; }
}
