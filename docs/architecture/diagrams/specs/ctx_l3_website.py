from svgkit import Stack

d = Stack("website · Level 3 · Components",
          "Layers 2 and 3 are the website's components W1 to W5 and the browser's own storage. "
          "Pages and Guest API calls pass the Ingress.")

d.layer(1, "People", [
    dict(col=3.5, span=5, icon="person", name="Guest", tech="[Persona: external]",
         desc="Swaps one coin for another, no account", color="n"),
])
d.via("uses the pages in the browser")
d.layer(2, "Pages", [
    dict(col=0, span=3, icon="browser", name="Information Pages", tech="[W4 · React pages]",
         desc="How it works, FAQ, terms, privacy, AML/KYC, support", color="a"),
    dict(col=3, span=3, icon="eye", name="Tracker", tech="[W3 · React page]",
         desc="Find an Exchange by Exchange ID or private link; opens the Status Page", color="a"),
    dict(col=6, span=3, icon="swap", name="Exchange Form", tech="[W1 · React page]",
         desc="Pair, amount, Estimate, addresses, action secret, create", color="a"),
    dict(col=9, span=3, icon="clock", name="Status Page", tech="[W2 · React page]",
         desc="Status, Deposit Address, approval and refund forms", color="a"),
], height=124)
d.via("in the browser\u00a0\u00a0", [("Web Storage", "b"), ("typed calls", "a")])
d.layer(3, "Browser code and storage", [
    dict(col=3, span=4.5, icon="database", name="Browser local storage", tech="[Store: Web Storage]",
         desc="Exchanges made in this browser, with their action secrets", color="b"),
    dict(col=7.5, span=4.5, icon="api", name="Guest API Client", tech="[W5 · generated TypeScript]",
         desc="Typed calls to /v1/guest, from the OpenAPI document", color="a"),
], height=104)
d.via("same origin\u00a0\u00a0", [("HTTPS", "t"), ("/v1/guest", "a")])
d.layer(4, "Front door", [
    dict(col=0, span=12, icon="gateway", name="Ingress", tech="[Container: platform, nginx locally]",
         desc="One origin; forwards only public routes. Pages are fetched through it too.",
         chips=["/  →  website", "/v1/guest  →  exchange-service"], color="t"),
], height=104)
d.via("HTTP")
d.layer(5, "Behind the ingress", [
    dict(col=0, span=7.5, icon="browser", name="website", tech="[Container: Next.js 16]",
         desc="Its Next.js server answers page requests with the HTML and scripts of the pages above", color="a"),
    dict(col=7.5, span=4.5, icon="service", name="exchange-service", tech="[Container: Spring Boot]",
         desc="Guest API, Estimator, Exchange Workflow", color="a"),
], height=92)
