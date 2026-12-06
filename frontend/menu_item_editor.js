/**
 * Add a menu item to the database based on text inputs
 * @returns {Promise<void>}
 */
async function addMenuItem() {
    const name = document.getElementById("name").value;
    const description = document.getElementById("description").value;
    const calories = document.getElementById("calories").value;

    const response = await fetch("/api/staff/add-menu-item", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({
            itemName: name,
            itemDescription: description,
            calories: calories
        })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to add menu item");
    await getMenuItems();
}

/**
 * Remove menu item when button is clicked
 * @param id menu item id to remove
 * @returns {Promise<void>}
 */
async function deleteMenuItem(id) {
    if (!confirm("Delete this menu item? All menus and reviews attached to this will disappear.")) return;

    const response = await fetch("/api/staff/delete-menu-item", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({
            menuItem: id
        })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to remove menu item");
    await getMenuItems();
}

/**
 * Handles the editor to list every menu item created for the site
 * @returns {Promise<void>}
 */
async function getMenuItems() {
    const response = await fetch("/api/staff/all-menu-items", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" }
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to get menu items");

    const container = document.getElementById("item-container");
    container.replaceChildren();
    for (const item of data.data) {
        const row = document.createElement("div");
        row.textContent = `${item.itemName} | ${item.itemDescription} | Calories: ${item.calories}   `;
        const edit = document.createElement("button");
        edit.textContent = "Edit";
        //TODO edit.href = `/item_review.html?itemid=${review.menuItem}&date=${review.menuDate}`;
        const remove = document.createElement("button");
        remove.textContent = "Delete";
        remove.onclick = () => deleteMenuItem(item.menuItem);
        row.appendChild(edit);
        row.appendChild(remove);
        container.appendChild(row);
    }
}

getMenuItems()