"use strict";

const percent = value => new Intl.NumberFormat("en", {
    style: "percent", maximumFractionDigits: 1
}).format(value);
const number = value => Number(value).toLocaleString("en");
const byId = id => document.getElementById(id);

function element(tag, content, className) {
    const node = document.createElement(tag);
    if (content !== undefined) node.textContent = content;
    if (className) node.className = className;
    return node;
}

async function api(url, options) {
    const response = await fetch(url, options);
    if (!response.ok) {
        const problem = await response.json().catch(() => ({}));
        throw new Error(problem.detail || problem.message || "Request failed (" + response.status + ").");
    }
    return response.json();
}

function startFinder() {
    const selected = new Map();
    const searchInput = byId("artist-search");
    const results = byId("artist-results");
    const status = byId("artist-status");
    const selection = byId("selection");
    const findButton = byId("find-button");
    let artists = [];
    let pendingSearch;
    let searchTimer;
    let activeRequest;

    function renderArtists() {
        results.replaceChildren();
        for (const artist of artists) {
            const row = element("li");
            const alreadySelected = selected.has(artist.id);
            const add = element("button", alreadySelected ? "Added" : "Add");
            add.type = "button";
            add.disabled = alreadySelected || selected.size >= 20;
            add.setAttribute("aria-label", "Add " + artist.name);
            add.addEventListener("click", () => {
                selected.set(artist.id, artist);
                updateSelection();
                const next = [...results.querySelectorAll("button")].find(button => !button.disabled);
                (next || searchInput).focus();
            });
            row.append(element("span", artist.name), add);
            results.append(row);
        }
    }

    function updateSelection() {
        if (activeRequest) activeRequest.abort();
        activeRequest = undefined;
        byId("matches").replaceChildren();
        byId("match-status").textContent = selected.size >= 5
            ? "Ready to find your music twins." : "Select your artists to get started.";
        byId("selection-count").textContent = selected.size + " / 20";
        byId("selection-help").textContent = selected.size === 20
            ? "Selection limit reached."
            : selected.size < 5 ? "Choose " + (5 - selected.size) + " more to search." : "Select up to 20 artists.";
        findButton.disabled = selected.size < 5;
        selection.replaceChildren();
        for (const artist of selected.values()) {
            const row = element("li");
            const remove = element("button", artist.name + " ×");
            remove.type = "button";
            remove.setAttribute("aria-label", "Remove " + artist.name);
            remove.addEventListener("click", () => {
                selected.delete(artist.id);
                updateSelection();
                (selection.querySelector("button") || searchInput).focus();
            });
            row.append(remove);
            selection.append(row);
        }
        renderArtists();
    }

    async function loadArtists() {
        const request = new AbortController();
        pendingSearch = request;
        status.textContent = "Searching artists…";
        try {
            const found = await api("/api/artists?search=" + encodeURIComponent(searchInput.value), {
                signal: request.signal
            });
            if (request.signal.aborted) return;
            artists = found;
            renderArtists();
            status.textContent = artists.length
                ? (artists.length === 30 ? "Showing the first 30 artists." : artists.length + " artists found.")
                : "No artists found.";
        } catch (error) {
            if (request.signal.aborted) return;
            status.textContent = error.message;
            results.replaceChildren();
        }
    }

    searchInput.addEventListener("input", () => {
        if (pendingSearch) pendingSearch.abort();
        clearTimeout(searchTimer);
        artists = [];
        results.replaceChildren();
        status.textContent = "Searching artists…";
        searchTimer = setTimeout(loadArtists, 180);
    });

    byId("match-form").addEventListener("submit", async event => {
        event.preventDefault();
        if (activeRequest || selected.size < 5) return;
        const request = new AbortController();
        activeRequest = request;
        findButton.disabled = true;
        const matchStatus = byId("match-status");
        const matches = byId("matches");
        matches.replaceChildren();
        matchStatus.textContent = "Comparing music preferences…";
        const query = new URLSearchParams({
            search: byId("search-method").value,
            similarity: byId("similarity-method").value
        });
        try {
            const response = await api("/api/match?" + query, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ artistIds: [...selected.keys()] }),
                signal: request.signal
            });
            if (request.signal.aborted) return;
            const performance = number(response.candidatesChecked) + " listeners checked · "
                + response.executionMs.toFixed(3) + " ms";
            matchStatus.textContent = response.matches.length
                ? performance : "No listeners shared an artist in their comparable top picks. " + performance;
            for (const match of response.matches) {
                matches.append(matchCard(match));
            }
        } catch (error) {
            if (!request.signal.aborted) matchStatus.textContent = error.message;
        } finally {
            if (activeRequest === request) {
                activeRequest = undefined;
                findButton.disabled = selected.size < 5;
            }
        }
    });

    loadArtists();
}

function addTerm(list, label, value) {
    const term = element("div");
    term.append(element("dt", label), element("dd", value));
    list.append(term);
}

function matchCard(match) {
    const card = element("article", undefined, "panel");
    const header = element("div", undefined, "match-head");
    header.append(element("h3", match.displayName), element("span", percent(match.similarity), "score"));
    const artists = element("dl", undefined, "match-artists");
    for (const [label, values] of [
        ["Common artists", match.commonArtists],
        ["Listener favorites", match.favoriteArtists],
        ["Recommended artists", match.recommendedArtists]
    ]) {
        addTerm(artists, label, values.map(artist => artist.name).join(", ") || "None");
    }
    card.append(header, element("p", "Listener ID " + match.userId + " · Community " + match.communityId, "muted"), artists);
    return card;
}

function table(container, headers, rows, pageSize = rows.length) {
    if (!rows.length) {
        container.append(element("p", "No results."));
        return;
    }
    const scroll = element("div", undefined, "table-scroll");
    scroll.tabIndex = 0;
    scroll.setAttribute("role", "region");
    scroll.setAttribute("aria-label", headers.join(", "));
    const grid = element("table");
    const heading = element("thead");
    const headerRow = element("tr");
    for (const header of headers) {
        const cell = element("th", header);
        cell.scope = "col";
        headerRow.append(cell);
    }
    heading.append(headerRow);
    const body = element("tbody");
    grid.append(heading, body);
    scroll.append(grid);
    container.append(scroll);

    let shown = 0;
    const more = element("button", undefined, "table-more");
    function appendRows() {
        for (const row of rows.slice(shown, shown + pageSize)) {
            const tableRow = element("tr");
            for (const cell of row) tableRow.append(element("td", cell));
            body.append(tableRow);
        }
        shown = Math.min(shown + pageSize, rows.length);
        more.textContent = "Show more (" + number(rows.length - shown) + " remaining)";
        if (shown === rows.length && document.activeElement === more) {
            scroll.focus();
        }
        more.hidden = shown === rows.length;
    }
    appendRows();
    if (!more.hidden) {
        more.addEventListener("click", appendRows);
        container.append(more);
    }
}

function svgElement(tag, attributes) {
    const node = document.createElementNS("http://www.w3.org/2000/svg", tag);
    for (const [attribute, value] of Object.entries(attributes)) node.setAttribute(attribute, value);
    return node;
}

function drawGraph(data) {
    const svg = byId("graph");
    const nodes = data.vertices;
    const positions = new Map();
    for (const [index, node] of nodes.entries()) {
        const angle = (index - 1) * 2 * Math.PI / (nodes.length - 1) - Math.PI / 2;
        const x = index === 0 ? 280 : 280 + 235 * Math.cos(angle);
        const y = index === 0 ? 210 : 210 + 168 * Math.sin(angle);
        positions.set(node.userId, { x, y });
    }
    for (const edge of data.edges) {
        const first = positions.get(edge.first);
        const second = positions.get(edge.second);
        const line = svgElement("line", {
            x1: first.x, y1: first.y, x2: second.x, y2: second.y,
            "stroke-width": 1 + edge.similarity, "stroke-opacity": .25 + edge.similarity * .6
        });
        const title = svgElement("title", {});
        title.textContent = edge.first + " and " + edge.second + " · " + percent(edge.similarity);
        line.append(title);
        svg.append(line);
    }
    for (const node of nodes) {
        const point = positions.get(node.userId);
        const circle = svgElement("circle", {
            cx: point.x, cy: point.y, r: 8, fill: "hsl(" + ((node.communityId * 137) % 360) + " 60% 70%)"
        });
        const title = svgElement("title", {});
        title.textContent = node.displayName + " · Community " + node.communityId;
        circle.append(title);
        const label = svgElement("text", { x: point.x, y: point.y - 12 });
        label.textContent = node.userId;
        svg.append(circle, label);
    }
    byId("graph-caption").textContent = number(nodes.length) + " sampled listeners · "
        + number(data.edges.length) + " sampled edges. Colors indicate communities.";
}

async function loadGraphAnalysis() {
    const status = byId("analysis-status");
    try {
        const [graph, communities, pairs] = await Promise.all([
            api("/api/graph"), api("/api/communities"), api("/api/pairs")
        ]);
        const stats = byId("graph-stats");
        for (const [label, value] of [
            ["Artists", number(graph.dataset.artists)], ["Listening records", number(graph.dataset.listeningRecords)],
            ["Listeners / vertices", number(graph.vertexCount)], ["Edges", number(graph.edgeCount)],
            ["Isolated listeners", number(graph.isolatedUsers)], ["Graph Top-K", graph.topK],
            ["Jaccard threshold", percent(graph.threshold)]
        ]) addTerm(stats, label, value);
        drawGraph(graph);

        const largest = communities.largestCommunity;
        byId("community-summary").textContent = number(communities.communityCount) + " communities"
            + (largest ? " · Largest is community " + largest.id + " (" + number(largest.size) + " listeners)." : ".");
        table(byId("community-table"), ["Community", "Members"], communities.communities
            .map(community => [community.id, number(community.size)]), 12);

        byId("pair-summary").textContent = number(pairs.pairs.length) + " pairs · "
            + number(pairs.matchedUsers) + " matched · " + number(pairs.unmatchedUsers) + " unmatched · "
            + percent(pairs.averageSimilarity) + " mean similarity · " + pairs.totalSimilarity.toFixed(2) + " total similarity";
        table(byId("pair-table"), ["Listener A", "Listener B", "Similarity"],
            pairs.pairs.map(pair => [pair.first, pair.second, percent(pair.similarity)]), 12);
        for (const id of ["graph-section", "community-section", "pair-section"]) byId(id).hidden = false;
        status.hidden = true;
    } catch (error) {
        status.textContent = error.message;
    }
}

async function loadBenchmark(container, name, title) {
    const section = element("details", undefined, "panel");
    section.append(element("summary", title));
    container.append(section);
    try {
        const response = await fetch("/results/" + name + ".csv");
        if (!response.ok) throw new Error("Missing CSV");
        // Benchmark rows use fixed, comma-free labels and numeric cells.
        const [header, ...rows] = (await response.text()).trim().split(/\r?\n/);
        const columns = header.split(",").map(column => column.replaceAll("_", " "));
        table(section, columns, rows.map(row => row.split(",")));
    } catch {
        section.append(element("p", "Benchmark results are unavailable. See the README for the benchmark command."));
    }
}

if (byId("finder")) startFinder();
if (byId("analysis")) {
    loadGraphAnalysis();
    const benchmarkList = byId("benchmarks");
    for (const [name, title] of [
        ["search", "Search performance"],
        ["sorting", "Sorting performance"],
        ["communities", "Community detection"],
        ["thresholds", "Threshold analysis"],
        ["greedy", "Greedy matching comparison"],
        ["recommendations", "Recommendation quality"]
    ]) loadBenchmark(benchmarkList, name, title);
}
