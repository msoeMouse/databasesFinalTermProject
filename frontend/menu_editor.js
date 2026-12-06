/**
 * Add a menu listing on a date
 * @returns {Promise<void>}
 */
async function addMenuListing() {
    const menuDate = document.getElementById("add-date").value;
    const menuItemId = document.getElementById("item").value;
    const period = document.getElementById("period").value;

    const response = await fetch("/api/staff/add-menu", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({
            menuDate: menuDate,
            menuItemId: menuItemId,
            mealPeriodName: period
        })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to delete menu listing");
    await getMenus();
}

/**
 * Delete a menu listing on a date
 * @param menuDate Date to remove from
 * @param menuItemId menu item to remove
 * @returns {Promise<void>}
 */
async function deleteMenuListing(menuDate, menuItemId) {
    console.log(menuDate);
    console.log(menuItemId);
    if (!confirm("Delete this item on this date? This menu item will remain in the database," +
        " but all reviews tied to this item on this date will be removed.")) return;
    const response = await fetch("/api/staff/delete-menu-on-date", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({
            menuDate: menuDate,
            menuItem: menuItemId
        })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to delete menu listing");
    await getMenus();
}

/**
 * Fill the dropdown HTML element with names of all menu items. Visually displays the names, but
 * the ID will be referenced instead
 * @returns {Promise<void>}
 */
async function fillOutMenuItemDropdown() {
    const response = await fetch("/api/staff/all-menu-items", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" }
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to get menu items");

    const dropdown = document.getElementById("item");

    for (const item of data.data) {
        const option = document.createElement("option");

        option.value = item.menuItem;
        option.textContent = item.itemName;

        dropdown.appendChild(option);
    }
}

/**
 * Handles the menu editor. Returns every menu item listed under a date.
 * @returns {Promise<void>}
 */
async function getMenus() {
    const response = await fetch("/api/staff/all-menus", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" }
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to get menus");

    const container = document.getElementById("menus-container");
    container.replaceChildren();

    let previousDateSeen = ""

    for (const menu of data.data) {
        if (menu.menuDate !== previousDateSeen) {
            previousDateSeen = menu.menuDate;
            const dateSeparator = document.createElement("h3");
            dateSeparator.textContent = menu.menuDate;
            container.appendChild(dateSeparator);
        }
        const row = document.createElement("div");
        row.textContent = `${menu.itemName}`;
        const remove = document.createElement("button");
        remove.textContent = "Remove From This Menu";
        remove.onclick = () => deleteMenuListing(menu.menuDate, menu.menuItemId);
        row.appendChild(remove);
        container.appendChild(row);
    }
}

fillOutMenuItemDropdown();
getMenus();