let updates = false;
let linuxFrame = false;
let highlighted = undefined;
let content = undefined;

function toggleUpdates() {
    const updateSlider = document.getElementById("updater-settings-enable-updates");
    if(updateSlider.classList.contains("active")) {
        updates = false;
        connector('sync.autoUpdates.off');
        updateSlider.classList.remove("active");
    } else {
        updates = true;
        connector('sync.autoUpdates.on');
        updateSlider.classList.add("active");
    }
}

function toggleLinuxFrame() {
    if(linuxFrame) {
        linuxFrame = false;
        connector('sync.linuxFrame.off');
    } else {
        linuxFrame = true;
        connector('sync.linuxFrame.on');
    }
}

function syncUpdates() {
    let channel = document.getElementById('updater-settings-update-channel').value;
    if(channel==="experimental") {
        if (!confirm("DANGER: If you set the update channel to \"experimental\" there is no way to revert to this app version. You will then receive the completely new NEX app with a new design and new features, but this is still a work in progress and may contain bugs. Are you sure you want to continue?") == true) {
            window.location.reload();
            return;
        }
    }
    connector('sync.updateChannel.'+channel);
}

function syncTheme() {
    setColors(document.getElementById("appearance-settings-theme").value);
}

function syncStartPage() {
    const startPage = document.getElementById("general-settings-start-page").value;
    connector("sync.startPage."+startPage);
    localStorage.setItem('settings.startPage', startPage);
}

function syncLanguage() {
    const language = document.getElementById("appearance-settings-language").value;
    connector("sync.language."+language);
    localStorage.setItem('settings.language', language);
    location.href = "../"+language+"/settings.html";
}

function syncVersion(version,nexus) {
    if(version) {
        log("Got version: "+version);
        const allTextNodes = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
        let node;
        while (node = allTextNodes.nextNode()) {
            node.nodeValue = node.nodeValue.replaceAll("${application.version}", version);
            if(nexus) {
                node.nodeValue = node.nodeValue.replaceAll("${nexus.version}", nexus);
            } else {
                node.nodeValue = node.nodeValue.replaceAll("${nexus.version}", "");
            }
        }
    } else {
        error("No version specified");
    }
}

function addGroup(title,id) {
    if(id) {
        if(title) {
            if (document.getElementById(id) == null) {
                const template = document.getElementById("settings-group-template");
                const group = template.cloneNode(true);
                group.id = id;
                group.querySelector("h3").innerText = title;
                template.parentNode.insertBefore(group,template);
            }
        }
    }
}

function addModuleSetting(icon,text,onclick,id,image,group) {
    let template;

    if(group) {
        template = document.getElementById(group).querySelector("#settings-module-template");
    } else {
        template = document.getElementById("settings-module-template");
    }

    const entry = template.cloneNode(true);
    if(!id) {
        id="unidentified";
    }
    entry.id = id;

    const img = entry.querySelector('img');
    const i = entry.querySelector('i');
    if(image===true) {
        if(i) {
            i.remove();
        }
        if(img) {
            if(icon) {
                img.src = icon;
            }
        }
    } else {
        if(img) {
            img.remove();
        }
        if(i) {
            if(icon) {
                i.classList = icon;
            }
        }
    }

    const p = entry.querySelector("p");
    if(p) {
        if(text) {
            p.innerText = text;
        }
    }

    if(onclick) {
        entry.onclick = function() {
            connector(onclick);
            log(entry.id);
        };
    }

    template.parentNode.insertBefore(entry,template);
}

function highlight(newHighlight) {
    if(newHighlight) {
        if(!newHighlight.classList.contains("highlighted")) {
            newHighlight.classList.add("highlighted");
            if(highlighted) {
                if(highlighted.classList.contains("highlighted")) {
                    highlighted.classList.remove("highlighted");
                }
            }
            highlighted = newHighlight;
            setTitle(newHighlight.innerText)
        }
    }
}

function setTitle(title) {
    if(title) {
        document.getElementById("settings-title").innerText = title;
    }
}

function setContent(newContent,newHighlight,url) {
    const f = document.getElementById('settings-custom-iframe');
    if (url) f.src = url;
    else f.removeAttribute("src");
    if(newHighlight) {
        newHighlight = document.getElementById(newHighlight);
    } else {
        newHighlight = document.getElementById(newContent+"-button")
    }
    newContent = document.getElementById(newContent);
    if(newContent) {
        if(!newContent.classList.contains("active")) {
            newContent.classList.add("active");
            if(content) {
                if(content.classList.contains("active")) {
                    content.classList.remove("active");
                }
            }
            content = newContent;
            document.querySelector(".settings-content-card").scrollTop = 0;
            if (content.id === "settings-minecraft" && !minecraftSettingsLoaded) minecraftRequest("settings");
            highlight(newHighlight);
        }
    }
}

function initSettings() {
    const urlParams = new URLSearchParams(window.location.search);
    let id = "settings-general";
    if(urlParams.get('t')) {
        id = urlParams.get("t");
        if(id==="modules") {
            setContent('settings-modules'); connector('sync.settings.modules');
        }
    }

    let hid = id+"-button";
    if(urlParams.get('h')) {
        hid = urlParams.get("h");
    }

    if(urlParams.get("u")) {
        setContent(id,hid,urlParams.get("u"));
    } else {
        setContent(id,hid);
    }
}

function addSettingsGroup(title,page,id) {
    if(title&&page) {
        const template = document.getElementById(page+"-group-template");
        const group = template.cloneNode(true);
        if(id) {
            group.id = id;
        } else {
            group.id = (page+"-"+title).replaceAll(" ", "-").replace(/[^a-z0-9-_]/gi, '').toLowerCase();
        }
        group.querySelector("h4").innerText = title;
        group.classList.remove("template");
        template.parentNode.insertBefore(group,template);
    }
}

function addSelectToGroup(title,group,id,options,onchangeRequest) {
    if(title&&group) {
        const g = document.getElementById(group);
        let i = (group+"-"+title).replaceAll(" ", "-").replace(/[^a-z0-9-_]/gi, '').toLowerCase();
        if(id) {
            i = id;
        }
        g.innerHTML += "<h3>"+title+" <span class='select'><label><select id='"+i+"'></select></label></span></h3>";
        if(options) {
            document.getElementById(i).innerHTML = options;
        }
        if(onchangeRequest) {
            document.getElementById(i).onchange = function () {
                connector(onchangeRequest+"."+document.getElementById(i).value);
            }
        } else {
            document.getElementById(i).onchange = function () {
                connector(i+"."+document.getElementById(i).value);
            }
        }
    }
}

function addToggleToGroup(title,group,id,onchangeRequest,defaultState) {
    if(title&&group) {
        const g = document.getElementById(group);
        let i = (group+"-"+title).replaceAll(" ", "-").replace(/[^a-z0-9-_]/gi, '').toLowerCase();
        if(id) {
            i = id;
        }
        g.innerHTML += "<h3>"+title+" <div id='"+i+"' class='toggle'><div class='toggle-slider'></div></div></h3>";
        const toggle = document.getElementById(i);
        if(defaultState) {
            if(defaultState===true) {
                toggle.classList.add("active");
            }
        }
        if(onchangeRequest) {
            toggle.onclick = function () {
                toggle.classList.toggle("active");
                connector(onchangeRequest+"."+toggle.classList.contains("active"));
            }
        } else {
            toggle.onclick = function () {
                toggle.classList.toggle("active");
                connector(i+"."+toggle.classList.contains("active"));
            }
        }
    }
}

function addValueToGroup(title,group,id,onclickRequest,defaultValue) {
    if(title&&group) {
        const g = document.getElementById(group);
        let i = (group+"-"+title).replaceAll(" ", "-").replace(/[^a-z0-9-_]/gi, '').toLowerCase();
        if(id) {
            i = id;
        }
        if(onclickRequest) {
            g.innerHTML += "<h3>" + title + " <span id='" + i + "' class='value flex'><div class='setting-value'></div><a class='setting-button'><i class='bx bxs-edit' onclick=\"connector('" + onclickRequest + "');\"></i></a></span></h3>";
        } else {
            g.innerHTML += "<h3>" + title + " <span id='" + i + "' class='value flex'><div class='setting-value'></div><a class='setting-button'><i class='bx bxs-edit' onclick=\"connector('" + i + "');\"></i></a></span></h3>";
        }
        if(defaultValue) {
            document.getElementById(i).querySelector(".setting-value").innerText = defaultValue;
        }
    }
}
let minecraftSettingsLoaded = false;
const settingsText = document.documentElement.lang === "de" ? {
    saved: "Gespeichert.", failed: "Minecraft-Einstellungen konnten nicht geladen oder gespeichert werden.",
    path: "Bitte einen vorhandenen, lesbaren Instanzordner angeben.",
    runtime: "Bitte ein Java-Installationsverzeichnis oder einen neuen Ordner für den automatischen Download angeben.",
    memory: "Bitte mindestens 1024 MiB Arbeitsspeicher angeben.",
    number: "Bitte eine positive ganze Zahl angeben."
} : {
    saved: "Saved.", failed: "Could not load or save Minecraft settings.",
    path: "Enter an existing, readable instance folder.", runtime: "Enter a Java installation directory or a new folder for the automatic download.",
    memory: "Enter at least 1024 MiB of memory.",
    number: "Enter a positive whole number."
};

function renderMinecraftSettings(values) {
    const form = document.getElementById("minecraft-form");
    for (const [name, value] of Object.entries(values)) {
        const input = form.elements.namedItem(name);
        if (input.type === "checkbox") input.checked = value;
        else input.value = Array.isArray(value) ? value.join("\n") : value;
    }
    minecraftSettingsLoaded = true;
    form.querySelector("fieldset").disabled = false;
    form.querySelector("[type=submit]").disabled = false;
    form.onsubmit = saveMinecraftSettings;
    form.oninput = () => document.getElementById("minecraft-settings-status").textContent = "";
}

function saveMinecraftSettings(event) {
    event.preventDefault();
    const form = event.target;
    const values = {};
    for (const input of form.querySelectorAll("[name]")) {
        if (input.type === "checkbox") values[input.name] = input.checked;
        else if (input.type === "number") values[input.name] = input.valueAsNumber;
        else if (input.tagName === "TEXTAREA") values[input.name] = input.value.split("\n").filter(line => line.trim());
        else values[input.name] = input.value.trim();
    }
    form.querySelector("fieldset").disabled = true;
    form.querySelector("[type=submit]").disabled = true;
    document.getElementById("minecraft-settings-status").textContent = languageText("Wird gespeichert …", "Saving…");
    minecraftRequest("save", JSON.stringify(values));
}

function minecraftSettingsSaved(invalidField) {
    const form = document.getElementById("minecraft-form");
    form.querySelector("fieldset").disabled = false;
    form.querySelector("[type=submit]").disabled = false;
    if (invalidField) form.elements.namedItem(invalidField)?.focus();
    document.getElementById("minecraft-settings-status").textContent = invalidField
        ? settingsText[invalidField.startsWith("java") ? "runtime" : invalidField] || settingsText.number : settingsText.saved;
}

function minecraftRequestFailed() {
    document.getElementById("minecraft-settings-status").textContent = settingsText.failed;
    document.querySelector("#minecraft-form fieldset").disabled = !minecraftSettingsLoaded;
    document.querySelector("#minecraft-form [type=submit]").disabled = !minecraftSettingsLoaded;
}

async function runSettingsAction(action) {
    try {
        await desktopRequest("app." + action);
    } catch (error) {
        document.getElementById("preferences-status").textContent = error.message;
    }
}

function addPreference(groupId, name, input) {
    const row = uiElement("label", null, "preference-row");
    row.append(uiElement("span", name), input);
    document.getElementById(groupId).append(row);
}

function bindRuntimeField(form, key) {
    const input = form.elements[key];
    const row = input.closest(".runtime-setting");
    const actions = uiElement("div", null, "desktop-actions runtime-actions");
    row.append(actions);
    const info = uiElement("small", null, "runtime-status");
    const status = document.getElementById("minecraft-settings-status");

    async function run(action) {
        actions.querySelectorAll("button").forEach(button => button.disabled = true);
        try {
            status.textContent = languageText("Bitte warten …", "Please wait…");
            if (action === "choose") {
                const value = await desktopRequest("folder.choose");
                if (value) input.value = value;
                else { status.textContent = ""; return; }
            } else if (action === "reset") {
                input.value = (await desktopRequest("runtime.info", {field: key})).managed;
            } else if (action === "install") {
                input.value = await desktopRequest("runtime.install", {field: key});
                info.textContent = languageText("Installiert", "Installed");
            } else {
                await desktopRequest("folder.open", {field: key});
            }
            status.textContent = action === "open" ? "" : languageText("Mit Speichern übernehmen.", "Save to apply.");
        } catch (error) {
            status.textContent = error.message;
        } finally {
            actions.querySelectorAll("button").forEach(button => button.disabled = false);
        }
    }

    actions.append(
        uiButton(languageText("Auswählen", "Choose"), () => run("choose"), "bx-folder"),
        uiButton(languageText("Öffnen", "Open"), () => run("open"), "bx-folder-open"),
        uiButton(languageText("Standard", "Default"), () => run("reset"), "bx-reset")
    );
    if (key !== "path") {
        actions.append(uiButton(languageText("Java installieren", "Install Java"), () => run("install"), "bx-download"));
        row.append(info);
        desktopRequest("runtime.info", {field: key}).then(runtime => {
            info.textContent = runtime.exists ? languageText("Installiert", "Installed") : languageText("Fehlt", "Missing");
        }).catch(error => { info.textContent = error.message; });
    }
}

async function loadSourceSettings() {
    const status = document.getElementById("sources-status");
    try {
        const sources = await desktopRequest("catalog.sources");
        for (const [source, name] of [["nex", "Zyndex / NEX"], ["modrinth", "Modrinth"], ["curseforge", "CurseForge"]]) {
            const input = uiElement("input");
            input.type = "checkbox";
            input.checked = sources[source];
            addPreference("indexes-group-default", name, input);
            input.onchange = async () => {
                input.disabled = true;
                try {
                    await desktopRequest("catalog.source", {source, enabled: input.checked});
                    status.textContent = "";
                } catch (error) {
                    input.checked = !input.checked;
                    status.textContent = error.message;
                } finally { input.disabled = false; }
            };
        }
    } catch (error) { status.textContent = error.message; }
}

addEventListener("DOMContentLoaded", async () => {
    const status = document.getElementById("preferences-status");
    const form = document.getElementById("minecraft-form");
    const navigation = document.getElementById("settings-navigation");
    const toggle = document.querySelector(".settings-navigation-toggle");
    function toggleNavigation(open) {
        navigation.classList.toggle("open", open);
        toggle.setAttribute("aria-expanded", String(open));
        if (!open && navigation.contains(document.activeElement)) toggle.focus();
    }
    toggle.onclick = () => toggleNavigation(!navigation.classList.contains("open"));
    for (const item of navigation.querySelectorAll("li[onclick]")) {
        item.tabIndex = 0;
        item.setAttribute("role", "button");
    }
    navigation.onkeydown = event => {
        if (event.target.matches("li") && ["Enter", " "].includes(event.key)) { event.preventDefault(); event.target.click(); }
    };
    document.addEventListener("click", event => {
        if (navigation.classList.contains("open") && !toggle.contains(event.target) &&
            (!navigation.contains(event.target) || event.target.closest("li"))) toggleNavigation(false);
    });
    document.addEventListener("keydown", event => {
        if (event.key === "Escape" && navigation.classList.contains("open")) { toggleNavigation(false); toggle.focus(); }
    });
    for (const [group, key, de, en, type, defaultValue] of [
        ["settings-general-appearance", "animations", "Animationen", "Animations", "checkbox", "true"],
        ["settings-general-appearance", "customAccentColor", "Eigene Akzentfarbe", "Custom accent colour", "checkbox", "false"],
        ["settings-general-appearance", "accentColor", "Akzentfarbe", "Accent colour", "color", "#8732ec"],
        ["settings-general-appearance", "borderRadius", "Eckenradius (rem)", "Corner radius (rem)", "number", ""]
    ]) {
        const input = uiElement("input");
        input.type = type;
        if (type === "checkbox") input.checked = appearanceValue(key, defaultValue) === "true";
        else input.value = appearanceValue(key, defaultValue);
        if (type === "number") {
            input.min = "0"; input.max = "2"; input.step = ".05";
            input.placeholder = languageText("Standard", "Default");
        }
        input.onchange = () => {
            if (input.reportValidity()) setAppearance(key, type === "checkbox" ? input.checked : input.value);
        };
        addPreference(group, languageText(de, en), input);
    }
    document.getElementById("desktop-scale").value = appearanceValue("scale", "0");
    for (const key of ["path", "java8", "java17", "java21", "java25"]) bindRuntimeField(form, key);
    loadSourceSettings();
    try {
        const prefs = await desktopRequest("app.preferences");
        document.getElementById("settings-global-application-version").textContent = prefs.version;
        for (const [key, de, en] of [
            ["discord", "Discord Rich Presence", "Discord Rich Presence"],
            ["mergeNavigation", "Integrierte Titelleiste (ab Neustart)", "Integrated title bar (after restart)"],
            ["killOnExit", "App beim Beenden sofort schließen", "Quit the app immediately on exit"],
            ["fallback", "Alternatives Fenster beim nächsten Start", "Fallback window on next start"]
        ]) {
            if (key === "mergeNavigation" && !prefs.supportsIntegratedTitlebar) continue;
            const input = uiElement("input");
            input.type = "checkbox"; input.checked = prefs[key];
            addPreference("desktop-preferences", languageText(de, en), input);
            input.onchange = async () => {
                input.disabled = true;
                try {
                    await desktopRequest("app.preference", {key, enabled: input.checked});
                    status.textContent = "";
                } catch (error) {
                    input.checked = !input.checked;
                    status.textContent = error.message;
                } finally { input.disabled = false; }
            };
        }
    } catch (error) { status.textContent = error.message; }
});
