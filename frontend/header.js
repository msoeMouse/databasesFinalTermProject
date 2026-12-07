/**
 * File: header.js
 * Brief: A header that is present on top of most pages. The header contains
 * information about current user information and a log-out button if a user
 * is signed in, otherwise contain a log-in and sign up option.
 * Author: Jack Brickl
 * Date: 11/23/2026
 */

let header = document.getElementById("account-header");
const isMenuPage = location.pathname === "/" || location.pathname.endsWith("/menu.html");

function apiHeaders() {
    return {
        "Content-Type": "application/x-www-form-urlencoded",
        "X-CSRF-Token": sessionStorage.getItem("csrfToken") || ""
    };
}

function accountRequestBody(fields = {}) {
    const body = new URLSearchParams(fields);
    body.set("id", sessionStorage.getItem("accountId") || "");
    return body;
}

if (!isMenuPage) {
    const menu = document.createElement("a");
    menu.textContent = "Menu";
    menu.href = "/";
    header.appendChild(menu);
}

/**
 * Get email and staff status from the authenticated session
 * @returns {Promise<{email: string, isStaff: boolean}|null|undefined>} account details, null for
 * invalid credentials, or undefined when the request fails
 */
async function displayEmail() {
    try {
        const response = await fetch("/api/account-information", {
            method: "POST",
            headers: apiHeaders(),
            body: accountRequestBody()
        });
        const data = await response.json();

        if (!response.ok) {
            console.error("Error with api request: " + response.statusText);
            if (response.status === 400 || response.status === 401 || response.status === 403) {
                sessionStorage.removeItem("loggedIn");
                sessionStorage.removeItem("csrfToken");
                sessionStorage.removeItem("accountId");
                return null;
            }
            return undefined;
        } else {
            return {email: data.email, isStaff: data.isStaff};
        }
    } catch (error) {
        console.error("Cannot request account information: " + error.message);
        return undefined;
    }
}

// if logged in, display account settings. if not logged in, provide options to log in or sign up
function displayLoginLinks() {
    const login = document.createElement("a");
    login.textContent = "Log In";
    login.href = "/login.html";
    const signup = document.createElement("a");
    signup.textContent = "Sign Up";
    signup.href = "/signup.html";

    header.appendChild(login);
    header.appendChild(signup);
}

async function displayAuthenticatedHeader() {
    const accountInfo = await displayEmail();
    if (accountInfo === null) {
        displayLoginLinks();
        return;
    }

    const accountName = document.createElement("p");
    accountName.textContent = accountInfo
        ? "Account: " + accountInfo.email
        : "Account information unavailable";

    const accountSettings = document.createElement("button");
    accountSettings.textContent = "Account Settings";
    accountSettings.onclick = () => {
        location.href = "/account_settings.html";
    };

    const logout = document.createElement("button");
    logout.textContent = "Log Out";
    logout.onclick = async () => {
        try {
            await fetch("/api/logout", {method: "POST", headers: apiHeaders()});
        } finally {
            sessionStorage.removeItem("loggedIn");
            sessionStorage.removeItem("csrfToken");
            sessionStorage.removeItem("accountId");
            location.reload();
        }
    };

    header.appendChild(accountName);
    if (accountInfo && accountInfo.isStaff) {
        const editItems = document.createElement("button");
        editItems.textContent = "Add Items";
        editItems.onclick = () => {
            location.href = "/menu_item_editor.html";
        };
        const editMenus = document.createElement("button");
        editMenus.textContent = "Add Items to Menus";
        editMenus.onclick = () => {
            location.href = "/menu_editor.html";
        };
        header.appendChild(editItems);
        header.appendChild(editMenus);
    }

    header.appendChild(accountSettings);
    header.appendChild(logout);
}

if (sessionStorage.getItem("loggedIn")) {
    displayAuthenticatedHeader();
} else {
    displayLoginLinks();
}