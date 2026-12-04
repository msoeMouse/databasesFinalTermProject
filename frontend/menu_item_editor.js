async function getMenuItems() {
    const response = await fetch("/api/staff/all-menu-items", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({ id: sessionStorage.getItem("accountId") })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to get menu items");

    const container = document.getElementById("item-container");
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

getMenuItems()