/**
 * File: account_settings.js
 * Brief: Interface that allows a user to change database information if they are signed in
 * Author: Jack Brickl
 * Date: 11/25/2026
 */

async function getAccount(){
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
            document.getElementById("changeEmail").value = data.email;
            document.getElementById("changePassword").value = data.password;
        }
    } catch (error) {
        console.error("Cannot request account information: " + error.message);
    }
}

/**
 * Contact the change-account-information endpoint to modify an account entry
 * @param field email or password - determines which field is changed
 * @returns {Promise<void>}
 */
async function updateAccount(field) {
    const body = new URLSearchParams({
        id: sessionStorage.getItem("accountId")
    });
    if (field === "email") body.set("email", document.getElementById("changeEmail").value);
    if (field === "password") body.set("password", document.getElementById("changePassword").value);

    const response = await fetch("/api/change-account-information", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to update account");
}

/**
 * Contact the delete-account endpoint to remove an account
 * @returns {Promise<void>}
 */
async function deleteAccount() {
    if (!confirm("Delete your account and all of its reviews?")) return;
    const response = await fetch("/api/delete-account", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({ id: sessionStorage.getItem("accountId") })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to delete account");
    sessionStorage.removeItem("accountId");
    window.location.href = "/login.html";
}

/**
 * Fetch all reviews from the account currently logged in
 * @returns {Promise<void>}
 */
async function getMyReviews() {
    const response = await fetch("/api/my-reviews", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({ id: sessionStorage.getItem("accountId") })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to get reviews");

    const container = document.getElementById("myReviews");
    container.replaceChildren();
    for (const review of data.data) {
        const row = document.createElement("div");
        row.textContent = `${review.itemName} - ${review.menuDate}: ${review.rating}/5 (item average ${review.averageRating.toFixed(1)})`;
        const edit = document.createElement("a");
        edit.textContent = " Edit";
        edit.href = `/item_review.html?itemid=${review.menuItem}&date=${review.menuDate}`;
        const remove = document.createElement("button");
        remove.textContent = "Delete";
        remove.onclick = () => deleteReview(review.menuItem, review.menuDate);
        row.appendChild(edit);
        row.appendChild(remove);
        container.appendChild(row);
    }
}

/**
 * Fetch the delete-review endpoint to delete a review posted by the currently logged in account
 * @param menuItem id of the menu item to remove
 * @param menuDate date of the review to be removed
 * @returns {Promise<void>}
 */
async function deleteReview(menuItem, menuDate) {
    const response = await fetch("/api/delete-review", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({
            accountId: sessionStorage.getItem("accountId"),
            menuItem,
            menuDate
        })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to delete review");
    await getMyReviews();
}

if (sessionStorage.getItem("accountId")) {
    getAccount();
    getMyReviews();
    document.getElementById("updateEmail").onclick = () =>
        updateAccount("email").catch(error => console.error(error.message));
    document.getElementById("updatePassword").onclick = () =>
        updateAccount("password").catch(error => console.error(error.message));
    document.getElementById("deleteAccount").onclick = () =>
        deleteAccount().catch(error => console.error(error.message));

} else {
    document.getElementById("settings").remove();
    const warning = document.createElement("h2");
    warning.textContent = "Please log in to change account settings!";
    document.body.appendChild(warning);
}