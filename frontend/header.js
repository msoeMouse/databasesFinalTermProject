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

if (!isMenuPage) {
    const menu = document.createElement("a");
    menu.textContent = "Menu";
    menu.href = "/";
    header.appendChild(menu);
}

/**
 * Get email and staff status from the authenticated session
 * @returns {Promise<{email: string, isStaff: boolean}>} the email of the account, and if they are
 * allowed access to staff-only menus
 */
async function displayEmail() {
    try {
        const response = await fetch("/api/account-information", {
            method: "POST",
            headers: apiHeaders()
        });
        const data = await response.json();

        if (!response.ok) {
            console.error("Error with api request: " + response.statusText);
            if (response.status === 401 || response.status === 403) {
                sessionStorage.removeItem("loggedIn");
                sessionStorage.removeItem("csrfToken");
                return null;
            }
            return {email: "", isStaff: false};
        } else {
            return {email: data.email, isStaff: data.isStaff};
        }
    } catch (error) {
        console.error("Cannot request account information: " + error.message);
    }
    return null;
}

// if logged in, display account settings. if not logged in, provide options to log in or sign up
if (sessionStorage.getItem("loggedIn")) {
    let accountName = document.createElement("p");
    displayEmail().then((accountInfo) => {
        if (!accountInfo) {
            location.reload();
            return;
        }
        accountName.textContent = "Account: " + accountInfo.email;

        if (accountInfo.isStaff) {
            let editItems = document.createElement("button");
            editItems.textContent = "Add Items";
            editItems.onclick = () => {
                location.href = "/menu_item_editor.html"
            }
            let editMenus = document.createElement("button");
            editMenus.textContent = "Add Items to Menus";
            editMenus.onclick = () => {
                location.href = "/menu_editor.html"
            }

            header.insertBefore(editItems, accountSettings);
            header.insertBefore(editMenus, accountSettings);
        }
    });

    let accountSettings = document.createElement("button");
    accountSettings.textContent = "Account Settings";
    accountSettings.onclick = () => {
        location.href = "/account_settings.html"
    }

    let logout = document.createElement("button");
    logout.textContent = "Log Out";
    logout.onclick = async () => {
        try {
            await fetch("/api/logout", {method: "POST", headers: apiHeaders()});
        } finally {
            sessionStorage.removeItem("loggedIn");
            sessionStorage.removeItem("csrfToken");
            location.reload();
        }
    }

    header.appendChild(accountName);
    header.appendChild(accountSettings);
    header.appendChild(logout);
} else {
    const login = document.createElement("a");
    login.textContent = "Log In";
    login.href = "/login.html";
    const signup = document.createElement("a");
    signup.textContent = "Sign Up";
    signup.href = "/signup.html";

    header.appendChild(login);
    header.appendChild(signup);
}