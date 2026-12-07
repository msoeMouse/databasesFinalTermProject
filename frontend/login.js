/**
 * File: login.js
 * Brief: Check if this user exists in the system, then allow the
 * user access to system if true
 * Author: Jack Brickl
 * Date: 11/12/2026
 */

const form = document.querySelector("form");

form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const status = document.getElementById("status");

    try {
        const response = await fetch("/api/login", {
            method: "POST",
            headers: { "Content-Type": "application/x-www-form-urlencoded" },
            body: new URLSearchParams({
                email: document.getElementById("email").value,
                password: document.getElementById("password").value
            })
        });
        const data = await response.json();

        if (!response.ok) {
            throw new Error(data.error || `Login failed: ${response.status}`);
        }

        sessionStorage.setItem("loggedIn", "true");
        sessionStorage.setItem("accountId", data.accountId);
        sessionStorage.setItem("csrfToken", data.csrfToken);
        status.textContent = "Login successful.";
        window.location.href = "/";
    } catch (error) {
        status.textContent = error.message;
    }
});