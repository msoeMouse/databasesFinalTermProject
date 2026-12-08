/**
 * Add a menu item to the database based on text inputs
 * @returns {Promise<void>}
 */
async function addMenuItem() {
    const name = document.getElementById("name").value;
    const description = document.getElementById("description").value;
    const calories = document.getElementById("calories").value;
    const id = document.getElementById("updateId").value;
    const allergens = Array.from(document.getElementById("allergens").selectedOptions)
        .map(option => option.value);

    const response = await fetch("/api/staff/add-menu-item", {
        method: "POST",
        headers: apiHeaders(),
        body: accountRequestBody({
            itemName: name,
            itemDescription: description,
            calories: calories,
            menuItemId: id,
            allergens: allergens.join(",")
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
        headers: apiHeaders(),
        body: accountRequestBody({
            menuItem: id
        })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to remove menu item");
    await getMenuItems();
}

/**
 * Fill the menu item's values into the text entries when the edit button is clicked
 * @param id id to put in
 * @param name name to put in
 * @param description description to reference
 * @param calories to fill in calories box
 * @param allergens allergens associated with the menu item
 */
function fillValuesForEditing(id, name, description, calories, allergens) {
    document.getElementById("updateId").value = id;
    document.getElementById("name").value = name;
    document.getElementById("description").value = description;
    document.getElementById("calories").value = calories;
    const selectedAllergenIds = new Set(allergens.map(allergen => String(allergen.id)));
    for (const option of document.getElementById("allergens").options) {
        option.selected = selectedAllergenIds.has(option.value);
    }
}

/**
 * Handles the editor to list every menu item created for the site
 * @returns {Promise<void>}
 */
async function getMenuItems() {
    const response = await fetch("/api/staff/all-menu-items", {
        method: "POST",
        headers: apiHeaders(),
        body: accountRequestBody()
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || "Unable to get menu items");
    console.log(data)
    const container = document.getElementById("item-container");
    container.replaceChildren();
    const allergenDropdown = document.getElementById("allergens");
    allergenDropdown.replaceChildren();
    for (const allergen of data.allergens) {
        const option = document.createElement("option");
        option.value = allergen.id;
        option.textContent = allergen.name;
        allergenDropdown.appendChild(option);
    }

    for (const item of data.data) {
        const row = document.createElement("div");
        row.textContent = `${item.itemName} | ${item.itemDescription} | Calories: ${item.calories}   `;
        const edit = document.createElement("button");
        edit.textContent = "Edit";
        edit.onclick = () => fillValuesForEditing(
            item.menuItem, item.itemName, item.itemDescription, item.calories, item.allergens
        );
        const remove = document.createElement("button");
        remove.textContent = "Delete";
        remove.onclick = () => deleteMenuItem(item.menuItem);
        row.appendChild(edit);
        row.appendChild(remove);
        const allergenSection = document.createElement("section");
        const allergenHeading = document.createElement("h4");
        allergenHeading.textContent = "Allergens";
        allergenSection.appendChild(allergenHeading);
        const allergenList = document.createElement("ul");
        for (const allergen of item.allergens) {
            const allergenName = document.createElement("li");
            allergenName.textContent = allergen.name;
            allergenList.appendChild(allergenName);
        }
        allergenSection.appendChild(allergenList);
        row.appendChild(allergenSection);
        container.appendChild(row);
    }
}

getMenuItems()