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

    console.log(data);

    const container = document.getElementById("item-container");
    container.replaceChildren();
    for (const item of data.data) {
        const row = document.createElement("div");
        row.textContent = `${item.itemName} | ${item.itemDescription} | Calories: ${item.calories}   `;
        const edit = document.createElement("button");
        edit.textContent = "Edit";
        //edit.href = `/item_review.html?itemid=${review.menuItem}&date=${review.menuDate}`;
        const remove = document.createElement("button");
        remove.textContent = "Delete";
        //remove.onclick = () => deleteReview(review.menuItem, review.menuDate);
        row.appendChild(edit);
        row.appendChild(remove);
        container.appendChild(row);
    }
}

getMenuItems()