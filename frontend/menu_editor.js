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
        //remove.onclick = () => deleteReview(review.menuItem, review.menuDate);
        row.appendChild(remove);
        container.appendChild(row);
    }
}

getMenus();