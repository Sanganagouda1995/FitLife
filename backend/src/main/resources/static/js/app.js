async function apiRequest(url, options = {}) {
    const requestOptions = {
        method: options.method || "GET",
        credentials: "same-origin",
        headers: {
            ...(options.headers || {})
        }
    };

    if (options.body !== undefined) {
        requestOptions.headers["Content-Type"] = "application/json";
        requestOptions.body = JSON.stringify(options.body);
    }

    const response = await fetch(url, requestOptions);

    const payload = await response.json().catch(() => ({}));

    if (!response.ok) {
        throw new Error(
            payload.message || `Request failed (${response.status})`
        );
    }

    return payload;
}

// Make API globally available to login.html and other pages.
window.API = {
    login: (email, password) =>
        apiRequest("/api/auth/login", {
            method: "POST",
            body: { email, password }
        }),

    register: (user) =>
        apiRequest("/api/auth/register", {
            method: "POST",
            body: user
        }),

    me: () => apiRequest("/api/auth/me"),

    logout: () =>
        apiRequest("/api/auth/logout", {
            method: "POST"
        }),

    dashboard: () => apiRequest("/api/dashboard"),

    profile: () => apiRequest("/api/profile"),

    saveProfile: (profile) =>
        apiRequest("/api/profile", {
            method: "PUT",
            body: profile
        }),

    progress: () => apiRequest("/api/progress"),

    saveProgress: (progress) =>
        apiRequest("/api/progress", {
            method: "POST",
            body: progress
        }),

    goal: () => apiRequest("/api/goals"),

    saveGoal: (goal) =>
        apiRequest("/api/goals", {
            method: "PUT",
            body: goal
        })
};

console.log("FitLife API loaded successfully");