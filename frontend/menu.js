/**
 * File: menu.js
 * Brief: Given a date, populate a list of menu items from the database
 * Author: Jack Brickl
 * Date: 11/12/2026
 */

/**
 * Reset the menu list without refreshing the page
 */
function resetMenu() {
    //https://www.geeksforgeeks.org/javascript/how-to-clear-the-content-of-a-div-using-javascript/
    const menu = document.getElementById("list");
    while (menu.firstChild) {
        menu.removeChild(menu.firstChild);
    }
}

/**
 * Populate the allergen filter options from the backend
 * @returns {Promise<void>} Promise that the fetch request is successful
 */
async function loadAllergens() {
    const allergenFilter = document.getElementById("allergenFilter");

    try {
        const response = await fetch("/api/allergens");
        const data = await response.json();

        if (!response.ok) {
            throw new Error(data.error || `Failed to get allergens: ${response.status}`);
        }

        for (const allergen of data.data) {
            const option = document.createElement("option");
            option.value = allergen;
            option.textContent = allergen;
            allergenFilter.appendChild(option);
        }
    } catch (error) {
        console.error("Request failed: " + error.message);
    }
}

/**
 * Get every item in the menu list and put it on the front page
 * @returns {Promise<void>} Promise that the fetch request is successful
 */
async function getMenu() {
    resetMenu()

    const menu = document.getElementById("list");

    try {
        const response = await fetch("/api/menu", {
            method: "POST",
            headers: { "Content-Type": "application/x-www-form-urlencoded" },
            body: new URLSearchParams({
                date: document.getElementById("dateInput").value,
                allergen: document.getElementById("allergenFilter").value
            })
        });
        const data = await response.json();

        if (!response.ok) {
            throw new Error(data.error || `Failed to get menu today: ${response.status}`);
        }

        //for each element in the response json, convert it into an element then append it
        const items = data.data;

        for (let i = 0; i < items.length; i += 1) {
            const menuItem = document.createElement("div");
            const name = document.createElement("p");
            const description = document.createElement("p");
            const calories = document.createElement("p");
            const allergies = document.createElement("p");
            const reviewMe = document.createElement("a");

            name.textContent = items[i].itemName;
            description.textContent = items[i].itemDescription;
            calories.textContent = items[i].calories + " calories";
            allergies.textContent = "Allergen(s): " + items[i].allergies;

            reviewMe.textContent = "Review Me!";
            reviewMe.href = "/item_review.html?itemid=" + items[i].itemId
            + "&date=" + document.getElementById("dateInput").value;

            menuItem.appendChild(name);
            menuItem.appendChild(description);
            menuItem.appendChild(calories);
            menuItem.appendChild(allergies);
            menuItem.appendChild(reviewMe);

            menuItem.className = "menuItem";

            menu.appendChild(menuItem);
        }


    } catch (error) {
        console.error("Request failed: " + error.message);
    }
}

document.getElementById("allergenFilter").addEventListener("change", getMenu);
loadAllergens().then(getMenu);
