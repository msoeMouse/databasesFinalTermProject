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

if (!isMenuPage) {
    const menu = document.createElement("a");
    menu.textContent = "Menu";
    menu.href = "/";
    header.appendChild(menu);
}

/**
 * Get email from account id
 * @returns {Promise<{email: string, isStaff: boolean}>} the email of the account, and if they are
 * allowed access to staff-only menus
 */
async function displayEmail() {
    try {
        const response = await fetch("/api/account-information", {
            method: "POST",
            headers: {"Content-Type": "application/x-www-form-urlencoded"},
            body: new URLSearchParams({
                id: sessionStorage.getItem("accountId")
            })
        });
        const data = await response.json();

        if (!response.ok) {
            console.error("Error with api request: " + response.statusText);
        } else {
            return {email: data.email, isStaff: data.isStaff};
        }
    } catch (error) {
        console.error("Cannot request account information: " + error.message);
    }
    return {email: "", isStaff: false};
}

// if logged in, display account settings. if not logged in, provide options to log in or sign up
if (sessionStorage.getItem("accountId")) {
    let accountName = document.createElement("p");
    displayEmail().then((accountInfo) => {
        accountName.textContent = "Account: " + accountInfo.email;

        if (accountInfo.isStaff) {
            let editItems = document.createElement("button");
            editItems.textContent = "Add Items";
            editItems.onclick = () => {
                location.href = "/account_settings.html"
            }
            let editMenus = document.createElement("button");
            editMenus.textContent = "Add Items to Menus";
            editMenus.onclick = () => {
                location.href = "/account_settings.html"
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
    logout.onclick = () => {
        sessionStorage.removeItem("accountId");
        location.reload();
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