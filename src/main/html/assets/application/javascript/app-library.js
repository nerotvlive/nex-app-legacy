let lastHighlighted = "";
let highlighted = "";
let moduleId = "shared";

function initLibrary(skipConnector) {
    const urlParams = new URLSearchParams(window.location.search);
    moduleId = urlParams.get("moduleId") ?? localStorage.getItem("settings.lastLibraryModule") ?? "minecraft";
    if (!urlParams.has("moduleId") && !optionExists("select-game-module", moduleId)) moduleId = "minecraft";
    document.getElementById("select-game-module").value = moduleId;
    document.querySelector(".library").classList.toggle("minecraft-library", moduleId === "minecraft");
    document.getElementById("minecraft-actions").hidden = moduleId !== "minecraft";
    if (moduleId === "minecraft") {
        setTitle(null, "Minecraft");
        minecraftRequest("library");
        return;
    }
    if (moduleId !== "-1") {
        if (!skipConnector) connector("sync.library.module." + moduleId);
        if (optionExists("select-game-module", moduleId)) document.getElementById("select-game-module").value = moduleId;
        if (urlParams.has("viewId")) showView(urlParams.get("viewId"));
    }
    console.log("[CONNECTOR] init.library");
}

function optionExists(selectId, value) {
    const selectElement = document.getElementById(selectId);
    const options = selectElement.options;
    for (let i = 0; i < options.length; i++) {
        if (options[i].value === value) {
            return true;
        }
    }
    return false;
}

function addModuleToList(title,moduleId,image) {
    const template = document.getElementById('add-module-option');
    const entry = template.cloneNode(true);
    entry.value = moduleId;
    entry.innerText = title;
    template.parentNode.insertBefore(entry,template);
}

function onModuleChange() {
    const module = document.getElementById('select-game-module').value;
    if(module) {
        if(module!=="-1") {
            localStorage.setItem("settings.lastLibraryModule",module);
            location.href = "library.html?moduleId="+module;
        } else {
            location.href = "library.html?moduleId=-1";
        }
    }
}

function highlight(id) {
    const highlight = document.getElementById(id);
    if(highlight) {
        const oldHighlight = document.getElementById(highlighted);
        if(oldHighlight) {
            if(oldHighlight.classList.contains("active")) {
                oldHighlight.classList.remove("active");
            }
        }
        if(!highlight.classList.contains("active")) {
            highlight.classList.add("active");
        }
        lastHighlighted = highlight;
        highlighted = id;
    }
}

function addAction(title,iconClass,onclick,id) {
    if(document.getElementById(id)) {
        return;
    }
    const actionTemplate = document.getElementById("group-actions-entry");
    const actionEntry = actionTemplate.cloneNode(true);
    actionEntry.querySelector("img").style.display = "none";
    actionEntry.querySelector("p").innerText = title;
    actionEntry.querySelector("i").classList = iconClass;
    actionEntry.id = id;
    if(onclick) {
        actionEntry.onclick = function () {
            eval(onclick);
        }
    }
    actionTemplate.parentNode.insertBefore(actionEntry,actionTemplate);
}

function addGroup(title,id) {
    if(document.getElementById(id)) {
        return;
    }
    const actionTemplate = document.getElementById("menu-group-template");
    const actionEntry = actionTemplate.cloneNode(true);
    actionEntry.querySelector("h3").innerText = title;
    actionEntry.querySelector("li").id = "template-"+id+"-entry";
    actionEntry.querySelector("li").style.display = "none";
    actionEntry.id = id;
    actionTemplate.parentNode.insertBefore(actionEntry,actionTemplate);
}

function addGroupEntry(groupId,title,id,image,select,launch) {
    if(document.getElementById(id)) {
        return;
    }
    const actionTemplate = document.getElementById("template-"+groupId+"-entry");
    const actionEntry = actionTemplate.cloneNode(true);

    actionEntry.id = id;
    actionEntry.style.display = "inherit";
    actionEntry.onclick = select || function () {
        connector("sync.button.library.menu.group."+groupId+"."+id);
    };
    if (launch) {
        actionEntry.addEventListener("dblclick", launch);
    } else {
        actionEntry.addEventListener("dblclick", () => {
            connector("async.java.button.launch." + id);
            actionEntry.querySelector("p").innerText = "Starting...";
            setTimeout(() => actionEntry.querySelector("p").innerText = title, 5000);
        });
    }
    if (select) {
        actionEntry.tabIndex = 0;
        actionEntry.setAttribute("role", "button");
        actionEntry.onkeydown = event => {
            if (event.key === "Enter" || event.key === " ") {
                event.preventDefault();
                select();
            }
        };
    }

    if(title) {
        actionEntry.querySelector("p").innerText = title;
    }

    const n = Math.floor(Math.random() * 6) + 1;
    let i = "";
    if(Math.random() < 0.5) {
        i="bx bx-dice-"+n;
    } else {
        i="bx bxs-dice-"+n;
    }
    if(image) {
        if(image!=="") {
            actionEntry.querySelector("i").style.display = "none";
            actionEntry.querySelector("img").src = image;
        } else {
            actionEntry.querySelector("img").style.display = "none";
            actionEntry.querySelector("i").classList = i;
        }
    } else {
        actionEntry.querySelector("img").style.display = "none";
        actionEntry.querySelector("i").classList = i;
    }

    actionTemplate.parentNode.insertBefore(actionEntry,actionTemplate);

    if(id === highlighted) {
        highlighted = "";
        highlight(id);
    }
}

function setTitle(img,text,options_) {
    const title = document.getElementById("title-name");
    const image = document.getElementById("title-image");
    const options = document.getElementById("title-options");
    if(text) {
        title.innerText = text;
    } else {
        title.innerText = ""
    }
    if(img) {
        image.style.display = "inherit";
        image.src = img;
    } else {
        image.style.display = "none";
        image.src = "";
    }
    if(options_) {
        options.style.display = "inherit";
        options.innerHTML = options_;
    } else {
        options.style.display = "none";
        options.innerHTML = "";
    }
    document.getElementById("library-overlay").classList.remove("active");
}

function toggleOverlay(button) {
    const overlay = document.getElementById("library-overlay");
    if(overlay.classList.contains("active")) {
        overlay.classList.remove("active");
        if(button) {
            document.getElementById(button).classList.remove("active");
        }
    } else {
        overlay.classList.add("active");
        if(button) {
            document.getElementById(button).classList.add("active");
        }
    }
}

function setOverlayContent(content) {
    document.getElementById("library-overlay").innerHTML = content;
}

function addOverlayContent(content) {
    document.getElementById("library-overlay").innerHTML += content;
}

function clearOverlay() {
    document.getElementById("library-overlay").innerHTML = "";
}

function setViewDescription(description) {
    const desc = document.getElementById("view-description");
    if(description) {
        desc.innerHTML = description;
    } else {
        desc.innerHTML = "<i class='bx bx-loader-alt bx-spin'></i> Loading...";
    }
}

function setViewImage(image_) {
    const image = document.getElementById("view-image");
    const container = document.getElementById("view-image-container");
    if(image_) {
        container.style.display = "inherit";
        image.src = image_;
    } else {
        container.style.display = "none";
        image.src = "";
    }
}

function showView(id) {
    document.getElementById("library-view").style.display = "inherit";
    document.querySelector(".cnt").style.backgroundImage = "url('')";
    setTitle(); setViewImage(); setViewDescription(); disableLaunch();
    connector("sync.library.module." + moduleId + ".view." + id);
    highlight(id);
}

function disableLaunch() {
    const button = document.getElementById("view-launch");
    setLaunch("LAUNCH","bx bx-x-circle");
}

let launchRequest = "";
function launch_() {
    if(launchRequest) {
        const button = document.getElementById("view-launch");
        if(button.classList.contains("active")) {
            connector(launchRequest);
        }
    }
}

function setLaunch(title,icon,className,connectorRequest) {
    const button = document.getElementById("view-launch");

    let launch = "LAUNCH";
    if(title) {
        launch = title;
    }
    button.querySelector("span").innerText = title;

    let i = "bx bx-rocket";
    if(icon) {
        i = icon;
    }
    button.querySelector("i").className = icon;

    let cN = "hover-wiggle";
    if(className) {
        cN = "hover-wiggle "+className;
    }
    button.className = cN;

    if(connectorRequest) {
        button.onclick = function () {
            launchRequest = connectorRequest;
            launch_();
            launchRequest = "";
        }
    } else {
        launchRequest = "";
        button.onclick = null;
    }
}

function enableLaunch() {
    const button = document.getElementById("view-launch");
    if(!button.classList.contains("active")) {
        button.classList.add("active");
    }
}

addEventListener("DOMContentLoaded", () => {
    document.getElementById("minecraft-creator").addEventListener("cancel", event => {
        if (document.querySelector("#minecraft-create-form fieldset").disabled) event.preventDefault();
    });
    disableLaunch(); initLibrary();
    if (new URLSearchParams(location.search).has("accounts")) showMinecraftAccounts();
});
const minecraftText = document.documentElement.lang === "de" ? {
    account: "nicht angemeldet", creating: "Instanz wird erstellt …",
    createFailed: "Instanz konnte nicht erstellt werden. Prüfe die Versionen und den Instanzordner.",
    manualVersion: "Keine Versionsvorschläge verfügbar. Du kannst die Version eingeben.",
    instances: "Installierte Instanzen", ready: "Starten", starting: "Startet …", running: "Erneut starten",
    failed: "Start fehlgeschlagen · Erneut versuchen", missing: "Instanz nicht gefunden",
    login: "Mit Microsoft anmelden", signingIn: "Anmeldung läuft …",
    loginFailed: "Anmeldung fehlgeschlagen · Erneut versuchen", error: "Bibliothek konnte nicht geladen werden."
} : {
    account: "Not signed in", creating: "Creating instance…",
    createFailed: "Could not create the instance. Check the versions and the instance folder.",
    manualVersion: "No version suggestions available. You can enter the version manually.",
    instances: "Installed instances", ready: "Launch", starting: "Starting…", running: "Launch again",
    failed: "Launch failed · Retry", missing: "Instance not found",
    login: "Sign in with Microsoft", signingIn: "Signing in…",
    loginFailed: "Sign-in failed · Retry", error: "Could not load the library."
};
let minecraftEntries = new Map();
let selectedMinecraft;
let signedIn = false;
let loginState = "login";

let accountName;
let createdPath;

function renderMinecraftLibrary(entries, authenticated, username) {
    signedIn = authenticated;
    accountName = username;
    updateMinecraftAccount();
    document.getElementById("overview-button").style.display = entries.length ? "flex" : "none";
    document.getElementById("minecraft-error").textContent = "";
    minecraftEntries = new Map(entries.map(entry => [entry.path, entry]));
    drawMinecraftGroups();
    document.getElementById("minecraft-empty").hidden = entries.length !== 0;
    document.getElementById("library-view").style.display = entries.length ? "flex" : "none";
    const requested = new URLSearchParams(location.search).get("viewId");
    const previous = minecraftEntries.get(createdPath || requested || selectedMinecraft?.path || localStorage.getItem("minecraft.lastInstance"));
    selectedMinecraft = null;
    if (entries.length) selectMinecraft(previous || entries[0]);
    if (minecraftEntries.has(createdPath)) createdPath = null;
}

function selectMinecraft(entry) {
    document.getElementById("library-overview").classList.remove("active");
    document.getElementById("library-overview").style.display = "none";
    document.getElementById("library-view").style.display = "flex";
    selectedMinecraft = entry;
    localStorage.setItem("minecraft.lastInstance", entry.path);
    highlight("mc-" + entry.path);
    setTitle(entry.icon, entry.name);
    setViewImage(entry.thumbnail);
    const detail = ["Minecraft " + entry.version, entry.loader, entry.summary].filter(Boolean);
    document.getElementById("view-description").textContent = detail.join(" · ");
    updateMinecraftButton();
}

function updateMinecraftButton() {
    if (!selectedMinecraft) return;
    let state = selectedMinecraft.state;
    if (!signedIn && ["ready", "running", "failed"].includes(state)) state = loginState;
    const enabled = ["ready", "running", "failed", "login", "loginFailed"].includes(state);
    const icon = {ready: "bx-rocket", running: "bx-rocket", login: "bx-log-in",
        starting: "bx-loader-alt bx-spin", signingIn: "bx-loader-alt bx-spin"};
    setLaunch(minecraftText[state], "bx " + (icon[state] || "bx-error"), enabled ? "active" : "");
    const button = document.getElementById("view-launch");
    button.disabled = !enabled;
    button.onclick = enabled ? launchMinecraft : null;
}

function launchMinecraft() {
    const entry = selectedMinecraft;
    if (!entry || !["ready", "running", "failed"].includes(entry.state)) return;
    if (!signedIn) {
        signInMinecraft();
        return;
    }
    minecraftLaunchState(entry.path, "starting");
    minecraftRequest("start", entry.path);
}

function updateMinecraftAccount() {
    const button = document.getElementById("minecraft-login");
    button.disabled = false;
    button.querySelector("p").textContent = signedIn ? accountName : minecraftText.account;
}

function signInMinecraft() {
    showMinecraftAccounts();
}

function minecraftLoginFinished(success, username) {
    accountName = username;
    signedIn = success;
    loginState = success ? "login" : "loginFailed";
    updateMinecraftAccount();
    updateMinecraftButton();
}

function minecraftLaunchState(path, state) {
    const entry = minecraftEntries.get(path);
    if (!entry) return;
    if (state === "login") {
        signedIn = false;
        loginState = "login";
        updateMinecraftAccount();
        state = "ready";
    }
    entry.state = state;
    if (selectedMinecraft === entry) updateMinecraftButton();
}

function openMinecraftCreator() {
    const dialog = document.getElementById("minecraft-creator");
    const form = document.getElementById("minecraft-create-form");
    form.reset();
    dialog.showModal();
    changeMinecraftLoader();
}

function changeMinecraftLoader() {
    const fields = document.getElementById("minecraft-create-form").elements;
    const loader = fields.loader.value;
    fields.minecraft.value = "";
    fields.loaderVersion.value = "";
    fields.loaderVersion.required = !["vanilla", "experimental"].includes(loader);
    document.getElementById("minecraft-loader-field").hidden = !fields.loaderVersion.required;
    document.getElementById("minecraft-game-versions").replaceChildren();
    document.getElementById("minecraft-loader-versions").replaceChildren();
    document.getElementById("minecraft-create-status").textContent = "";
    minecraftRequest("versions", JSON.stringify({loader, minecraft: ""}));
}

function changeMinecraftVersion() {
    const fields = document.getElementById("minecraft-create-form").elements;
    fields.loaderVersion.value = "";
    document.getElementById("minecraft-loader-versions").replaceChildren();
    if (fields.loaderVersion.required && fields.minecraft.value.trim()) {
        minecraftRequest("versions", JSON.stringify({loader: fields.loader.value, minecraft: fields.minecraft.value.trim()}));
    }
}

function minecraftVersions(loader, minecraft, versions) {
    const form = document.getElementById("minecraft-create-form");
    const fields = form.elements;
    if (!document.getElementById("minecraft-creator").open || form.querySelector("fieldset").disabled
        || fields.loader.value !== loader || (minecraft && fields.minecraft.value.trim() !== minecraft)) return;
    const list = document.getElementById(minecraft ? "minecraft-loader-versions" : "minecraft-game-versions");
    list.replaceChildren(...(versions || []).map(version => new Option(version, version)));
    const input = minecraft ? fields.loaderVersion : fields.minecraft;
    document.getElementById("minecraft-create-status").textContent = versions?.length ? "" : minecraftText.manualVersion;
    if (!input.value && versions?.length) {
        input.value = versions[0];
        if (!minecraft) changeMinecraftVersion();
    }
}

function createMinecraftInstance(event) {
    event.preventDefault();
    const form = event.target;
    const fields = form.elements;
    const fieldset = form.querySelector("fieldset");
    if (fieldset.disabled) return;
    fields.name.value = fields.name.value.trim();
    fields.minecraft.value = fields.minecraft.value.trim();
    fields.loaderVersion.value = fields.loaderVersion.value.trim();
    if (!form.reportValidity()) return;
    fieldset.disabled = true;
    document.getElementById("minecraft-create-status").textContent = minecraftText.creating;
    minecraftRequest("create", JSON.stringify({
        name: fields.name.value, minecraft: fields.minecraft.value,
        loader: fields.loader.value, loaderVersion: fields.loaderVersion.value
    }));
}

function minecraftCreated(path) {
    createdPath = path;
    document.querySelector("#minecraft-create-form fieldset").disabled = false;
    document.getElementById("minecraft-creator").close();
    minecraftRequest("library");
}

function minecraftRequestFailed(action) {
    if (action === "versions") {
        const form = document.getElementById("minecraft-create-form");
        if (!form.querySelector("fieldset").disabled) document.getElementById("minecraft-create-status").textContent = minecraftText.manualVersion;
    } else if (action === "create") {
        document.querySelector("#minecraft-create-form fieldset").disabled = false;
        document.getElementById("minecraft-create-status").textContent = minecraftText.createFailed;
    } else if (action === "login") {
        minecraftLoginFinished(false);
    } else {
        document.getElementById("minecraft-error").textContent = minecraftText.error;
    }
}
