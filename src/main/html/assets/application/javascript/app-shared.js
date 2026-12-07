function toggleMainMenu() {
    const menu = document.getElementById('menu');
    const submenu = document.getElementById('submenu');
    if(menu) {
        if(menu.classList.contains('active')) {
            if(!menu.classList.contains('inactive')) {
                menu.classList.add('inactive');
            }
            localStorage.setItem("menu.menu",'inactive');
            menu.classList.remove('active');
            if(submenu) {
                submenu.classList.add('active');
                localStorage.setItem("menu.submenu",'active');
                submenu.classList.remove('inactive');
            }
        } else {
            menu.classList.add('active');
            localStorage.setItem("menu.menu",'active');
            if(menu.classList.contains('inactive')) {
                menu.classList.remove('inactive');
            }
            if(submenu) {
                submenu.classList.add('inactive');
                localStorage.setItem("menu.submenu",'inactive');
                submenu.classList.remove('active');
            }
        }
    }
}

function initMainMenu(active) {
    if(active==null) {
        if(initMenu('menu')) {
            deactivateMenu('submenu',true);
        } else {
            activateMenu('submenu',true);
        }
    } else {
        if(initMenu('menu')) {
            if(!active) {
                deactivateMenu('menu');
                activateMenu('submenu');
            } else {
                activateMenu('submenu');
            }
        } else {
            if(active) {
                activateMenu('menu');
                deactivateMenu('submenu');
            } else {
                activateMenu('submenu');
            }
        }
    }
    if(document.getElementById('menu').classList.contains('active')) {
        localStorage.setItem("menu.menu","active");
        localStorage.setItem("menu.submenu","inactive");
    } else {
        localStorage.setItem("menu.menu","inactive");
        localStorage.setItem("menu.submenu","active");
    }
}

function changeThemeColors() {
    if(colors==="automatic") {
        setColors("automatic");
    } else if(colors==="../assets/cronos/css/app-colors-dark.css") {
        setColors("../assets/cronos/css/app-colors-light.css");
    } else if(colors==="../assets/cronos/css/app-colors-light.css") {
        setColors("../assets/application/css/app-colors-zyneon.css");
    } else {
        setColors("../assets/cronos/css/app-colors-dark.css");
    }
}

function preventClick(id) {
    document.getElementById(id).addEventListener('click', function(event) {
        event.preventDefault();
    });
}

function log(message) {
    console.log("[LOG] [UI] "+message)
}

function err(message) {
    console.log("[ERR] [UI] "+message)
}

function deb(message) {
    console.log("[DEB] [UI] "+message)
}

function error(message) {
    err(message);
}

function debug(message) {
    deb(message);
}

const colorSchemeQuery = window.matchMedia("(prefers-color-scheme: dark)");

function handleColorSchemeChange(e) {
    if(colors==="automatic") {
        setColors(colors);
    }
}

colorSchemeQuery.addListener(handleColorSchemeChange);

function setMenuPanel(img,title,description,show) {
    hideMenuPanel();
    const pTitle = document.getElementById("panel-title");
    pTitle.innerHTML = "";
    if(title) {
        pTitle.innerHTML = title;
    }

    const pDescription = document.getElementById("panel-description");
    pDescription.innerHTML = "";
    if(description) {
        pDescription.innerHTML = description;
    }

    const image = document.getElementById("panel-image");
    image.src = "";
    if(img) {
        image.src = img;
        document.getElementById("menu-panel").querySelector("p").classList.remove("active");
    } else {
        image.style.display = "none";
        document.getElementById("menu-panel").querySelector("p").classList.add("active");
    }

    if(show) {
        if(show===true) {
            showMenuPanel();
        }
    }
}

function showMenuPanel() {
    document.getElementById("menu-panel").style.display = "inherit";

}

function hideMenuPanel() {
    document.getElementById("menu-panel").style.display = "none";
}

function decodeURL(string) {
    string = decodeURIComponent(decodeURI(string));
    string = string.replaceAll("%plus%","+");
    return string;
}

function openUrl(url) {
    if(desktop) {
        connector("open.url."+url);
    } else {
        window.open(url, '_blank');
    }
}

const listInputs = new Map();

function initializeListInput(id) {
    const input = document.getElementById(id);
    if(input) {
        if (listInputs.has(id)) {
            listInputs.delete(id);
        }

        const list = [];
        listInputs.set(id, list);

        input.addEventListener('keydown', (event) => {
            if (event.keyCode === 13) {
                event.preventDefault();
                if(!list.includes(input.querySelector( "input").value)&&input.querySelector( "input").value !== "") {
                    listInputs.get(id).push(input.querySelector("input").value);
                    connector(id+".add."+input.querySelector("input").value);
                }
                input.querySelector("input").value = "";
                syncListInput(id);
            }
        });
    }
}

function syncListInput(id) {
    const input = document.getElementById(id);
    if(input) {
        if(listInputs.has(id)) {
            const list = listInputs.get(id);
            input.querySelector(".list-input-content").innerHTML = "";
            for (let i = 0; i < list.length; i++) {
                input.querySelector(".list-input-content").innerHTML += "<span class='list-input-item'>" + list[i] + " <i onclick=\"removeStringFromListInput('"+id+"','"+list[i]+"');\" class='bx bx-x'></i></span>";
            }
        }
    }
}

function removeStringFromListInput(id,string) {
    if(listInputs.has(id)) {
        for (let i = 0; i < listInputs.get(id).length; i++) {
            if(listInputs.get(id)[i] === string) {
                listInputs.get(id).splice(i, 1);
                syncListInput(id);
                connector(id+".remove."+string);
                break;
            }
        }
    }
}
function minecraftRequest(action, value) {
    const request = "minecraft." + action + (value === undefined ? "" : "." + encodeURIComponent(value));
    if (typeof window.resolve === "function") {
        window.resolve(request);
    } else {
        connector("async." + request);
    }
}

const desktopRequests = new Map();
const desktopPageId = Math.random().toString(36).slice(2);
let desktopSequence = 0;
const languageText = (de, en) => document.documentElement.lang === "de" ? de : en;

function desktopRequest(action, data = {}) {
    const id = desktopPageId + "-" + (++desktopSequence);
    return new Promise((resolve, reject) => {
        const timer = setTimeout(() => {
            desktopRequests.delete(id);
            reject(new Error(languageText("Zeitüberschreitung", "Request timed out")));
        }, action.startsWith("accounts.") || action === "runtime.install" || action === "instance.update" ? 600000 : 90000);
        desktopRequests.set(id, {resolve, reject, timer});
        minecraftRequest("request", JSON.stringify({id, action, data}));
    });
}

function resolveDesktopRequest(id, result, error) {
    const pending = desktopRequests.get(id);
    if (!pending) return;
    clearTimeout(pending.timer);
    desktopRequests.delete(id);
    if (error) pending.reject(new Error(error));
    else pending.resolve(result);
}

function uiElement(tag, text, className) {
    const node = document.createElement(tag);
    if (text != null) node.textContent = text;
    if (className) node.className = className;
    return node;
}

function uiButton(text, action, icon) {
    const node = uiElement("button", text);
    node.type = "button";
    node.onclick = action;
    if (icon) {
        const glyph = uiElement("i", null, "bx " + icon);
        glyph.setAttribute("aria-hidden", "true");
        node.prepend(glyph, " ");
    }
    return node;
}

function desktopDialog(title) {
    const dialog = uiElement("dialog", null, "desktop-dialog");
    dialog.setAttribute("aria-label", title);
    const header = uiElement("header");
    const close = uiButton("×", () => dialog.close());
    close.setAttribute("aria-label", languageText("Schließen", "Close"));
    header.append(uiElement("h2", title), close);
    const body = uiElement("div", null, "dialog-body");
    const status = uiElement("p", null, "dialog-status");
    status.setAttribute("role", "status");
    dialog.append(header, body, status);
    document.body.append(dialog);
    dialog.addEventListener("close", () => dialog.remove(), {once: true});
    dialog.showModal();
    return {dialog, body, status};
}

function appearanceValue(key, fallback) {
    return localStorage.getItem("settings.appearance."+key) ?? fallback;
}
function setAppearance(key,value) {
    localStorage.setItem("settings.appearance."+key,String(value));
    applyAppearance();
}
function applyAppearance() {
    const root = document.documentElement;
    root.classList.toggle("reduce-motion",appearanceValue("animations","true")==="false");
    const color = appearanceValue("accentColor","");
    if (appearanceValue("customAccentColor","false")==="true" && /^#[0-9a-f]{6}$/i.test(color)) root.style.setProperty("--accent",color);
    else root.style.removeProperty("--accent");
    const radius=appearanceValue("borderRadius","");
    root.classList.toggle("custom-radius",radius !== "");
    root.style.setProperty("--user-radius",Math.min(2,Math.max(0,Number(radius)))+"rem");
    const scale=Number(appearanceValue("scale","0"));
    root.style.zoom=scale ? Math.pow(1.15,Math.max(-2.5,Math.min(2.5,scale))) : "";
    const menu=document.getElementById("menu"), panel=document.getElementById("menu-panel");
    if (!menu || !panel) return;
    menu.classList.toggle("inline-panel",appearanceValue("panelInlined","false")==="true");
    panel.classList.toggle("floating-panel",appearanceValue("panelFloating","false")==="true");
    let links=panel.querySelector(".panel-links");
    if (!links) { links=uiElement("nav",null,"panel-links"); panel.append(links); }
    links.replaceChildren();
    for (const [page,key,icon] of [["downloads","downloadsInPanel","bx-download"],["settings","settingsInPanel","bx-cog"]]) {
        const original=menu.querySelector("li:has(.bxs-"+(page==="settings" ? "cog" : "download")+")");
        const moved=appearanceValue(key,"false")==="true";
        if (original) original.hidden=moved;
        if (moved) {
            const a=uiElement("a"); a.href=page+".html"; a.title=page==="settings" ? languageText("Einstellungen","Settings") : "Downloads";
            a.setAttribute("aria-label",a.title); a.append(uiElement("i",null,"bx "+icon)); links.append(a);
        }
    }
    panel.classList.toggle("with-links",Boolean(links.children.length));
}
addEventListener("DOMContentLoaded",applyAppearance);

addEventListener("DOMContentLoaded", () => {
    if (window.self !== window.top) return;
    if (typeof window.getUrl === "function") window.getUrl(location.href);
    if (window.nexIntegratedTitlebar !== true || typeof window.startWindowDrag !== "function") return;

    const bar = uiElement("div");
    bar.id = "desktop-window-controls";
    const title = uiElement("span", "NEX App", "window-caption");
    const logo = uiElement("img");
    logo.src = "../favicon.ico";
    logo.alt = "";
    title.prepend(logo);
    bar.append(title);
    bar.onmousedown = event => {
        if (event.button === 0 && !event.target.closest("button")) window.startWindowDrag();
    };
    bar.ondblclick = event => {
        if (!event.target.closest("button")) window.toggleMaximizeWindow();
    };
    for (const [label, icon, action] of [
        [languageText("Minimieren", "Minimize"), "bx-minus", "minimizeWindow"],
        [languageText("Maximieren / Wiederherstellen", "Maximize / restore"), "bx-square", "toggleMaximizeWindow"],
        [languageText("Schließen", "Close"), "bx-x", "closeWindow"]
    ]) {
        const button = uiButton("", () => window[action](), icon);
        button.title = label;
        button.setAttribute("aria-label", label);
        bar.append(button);
    }
    document.body.prepend(bar);
    document.body.classList.add("integrated-titlebar");
});
