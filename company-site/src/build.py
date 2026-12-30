#!/usr/bin/env python3
"""
Builds the labnexa.in site into company-site/public/: the home page, /lims/, /ris/, the shared stylesheet,
sitemap.xml and robots.txt. Run:  python3 company-site/src/build.py
Deploy:  rsync -a --delete company-site/public/ /var/www/labnexa/
"""
import json
import shutil
from datetime import date
from html import escape
from pathlib import Path

SRC = Path(__file__).resolve().parent
ROOT = SRC.parent
OUT = ROOT / "public"
SITE = "https://labnexa.in"
EMAIL = "hello@labnexa.in"
TODAY = date.today().isoformat()

LOGO_SVG = ('<svg width="28" height="28" viewBox="0 0 26 26" aria-hidden="true"><rect width="26" height="26" rx="7" fill="#10212E"/>'
            '<path d="M8 7v12h10" stroke="#FAFBFB" stroke-width="2.4" fill="none" stroke-linecap="round" stroke-linejoin="round"/>'
            '<circle cx="17" cy="10" r="2.4" fill="#7FC4E0"/></svg>')

ORG = {
    "@type": "Organization",
    "@id": SITE + "/#org",
    "name": "LabNexa",
    "url": SITE + "/",
    "logo": SITE + "/assets/logo-512.png",
    "email": EMAIL,
    "description": "LIMS software for pathology labs and RIS / PACS software for radiology centres in India.",
    "areaServed": {"@type": "Country", "name": "India"},
    "contactPoint": [{"@type": "ContactPoint", "contactType": "sales", "email": EMAIL,
                      "areaServed": "IN", "availableLanguage": ["English", "Hindi"]}],
}
WEBSITE = {"@type": "WebSite", "@id": SITE + "/#website", "url": SITE + "/", "name": "LabNexa",
           "publisher": {"@id": SITE + "/#org"}, "inLanguage": "en-IN"}

TICK = ('<span class="tick"><svg width="11" height="11" viewBox="0 0 12 12"><path d="M2.5 6.2 5 8.6 9.5 3.6" stroke="{c}" '
        'stroke-width="1.8" fill="none" stroke-linecap="round" stroke-linejoin="round"/></svg></span>')


def head(title, desc, path, extra_ld, og_title=None):
    url = SITE + path
    ld = {"@context": "https://schema.org", "@graph": [ORG, WEBSITE] + extra_ld}
    return f"""<!DOCTYPE html>
<html lang="en-IN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>{escape(title)}</title>
<meta name="description" content="{escape(desc)}" />
<link rel="canonical" href="{url}" />
<meta name="robots" content="index, follow, max-image-preview:large" />
<meta name="theme-color" content="#10212E" />
<meta property="og:type" content="website" />
<meta property="og:site_name" content="LabNexa" />
<meta property="og:locale" content="en_IN" />
<meta property="og:title" content="{escape(og_title or title)}" />
<meta property="og:description" content="{escape(desc)}" />
<meta property="og:url" content="{url}" />
<meta property="og:image" content="{SITE}/assets/og-image.png" />
<meta property="og:image:width" content="1200" />
<meta property="og:image:height" content="630" />
<meta property="og:image:alt" content="LabNexa: LIMS and RIS software for diagnostic centres" />
<meta name="twitter:card" content="summary_large_image" />
<meta name="twitter:title" content="{escape(og_title or title)}" />
<meta name="twitter:description" content="{escape(desc)}" />
<meta name="twitter:image" content="{SITE}/assets/og-image.png" />
<link rel="icon" href="/favicon.ico" sizes="48x48" />
<link rel="icon" href="/assets/favicon.svg" type="image/svg+xml" />
<link rel="apple-touch-icon" href="/assets/apple-touch-icon.png" />
<link rel="manifest" href="/site.webmanifest" />
<link rel="preload" href="/assets/fonts/familjen-600.woff2" as="font" type="font/woff2" crossorigin />
<link rel="preload" href="/assets/fonts/plex-400.woff2" as="font" type="font/woff2" crossorigin />
<link rel="stylesheet" href="/assets/site.css?v={TODAY}" />
<script type="application/ld+json">{json.dumps(ld, ensure_ascii=False)}</script>
</head>
<body>
"""


def header(home=False):
    p = "" if home else "/"
    return f"""
<header>
  <div class="wrap">
    <nav aria-label="Main">
      <a class="brand" href="/">{LOGO_SVG}LabNexa</a>
      <div class="navlinks">
        <a class="hide-sm" href="/lims/">LIMS</a>
        <a class="hide-sm" href="/ris/">RIS</a>
        <a class="hide-sm" href="{p}#how">How we start</a>
        <a class="btn btn-dark" href="{p}#contact">Talk to us</a>
      </div>
    </nav>
  </div>
</header>
"""


FOOTER = f"""
<footer>
  <div class="wrap foot">
    <span>© <span id="yr">{date.today().year}</span> LabNexa · Software for diagnostic centres in India</span>
    <nav aria-label="Footer">
      <a href="/lims/">LIMS for pathology labs</a>
      <a href="/ris/">RIS for radiology centres</a>
      <a href="https://ris.labnexa.in">LabNexa RIS site</a>
      <a href="https://ris.labnexa.in/login">Sign in</a>
      <a href="mailto:{EMAIL}">{EMAIL}</a>
    </nav>
  </div>
</footer>
"""


def faq_html(items, title="Questions centres ask us"):
    rows = "\n".join(
        f'        <details><summary>{escape(q)}</summary><p>{escape(a)}</p></details>' for q, a in items)
    return f"""
  <section id="faq" class="band white">
    <div class="wrap sec faq-wrap">
      <div class="sec-head"><h2>{escape(title)}</h2></div>
      <div class="faq">
{rows}
      </div>
    </div>
  </section>
"""


def faq_ld(items, path):
    return {"@type": "FAQPage", "@id": SITE + path + "#faq",
            "mainEntity": [{"@type": "Question", "name": q, "acceptedAnswer": {"@type": "Answer", "text": a}} for q, a in items]}


def breadcrumb(name, path):
    return {"@type": "BreadcrumbList", "itemListElement": [
        {"@type": "ListItem", "position": 1, "name": "LabNexa", "item": SITE + "/"},
        {"@type": "ListItem", "position": 2, "name": name, "item": SITE + path}]}


def features_html(items, color):
    cards = "\n".join(
        f'        <div class="feat">{TICK.format(c=color)}<div><h3>{escape(t)}</h3><p>{escape(d)}</p></div></div>' for t, d in items)
    return cards


# ── Content ─────────────────────────────────────────────────────────────────

HOME_FAQ = [
    ("What does LabNexa make?",
     "Two products for diagnostic centres in India: LabNexa LIMS for pathology and clinical labs, and LabNexa RIS for radiology and imaging centres, with DICOM images and reporting."),
    ("Can we try the software before we buy?",
     "Yes. We give you a free demo account for a few days, set up with your centre's name, so your staff can try the daily work themselves."),
    ("Does it work for a centre with many branches?",
     "Yes. Each branch has its own staff, prices and daily collection report, and the owner sees all branches together."),
    ("Can the LIMS take results directly from our analysers?",
     "Yes. Analysers send results to the LIMS over standard lab interfaces such as ASTM and HL7, so results are not typed by hand."),
    ("How much does it cost?",
     "It depends on the product, your monthly volume and the number of branches. Tell us about your centre through the form and we will share a quote."),
]

LIMS_FEATURES = [
    ("Registration, billing and barcode labels", "Register the patient, bill the tests and print barcode labels for each sample at the counter."),
    ("Analyser interfacing", "Results come straight from your lab analysers over ASTM and HL7, so nobody re-types numbers."),
    ("Validation before the report", "Values outside the reference range are flagged, and the pathologist checks and signs before the report goes out."),
    ("Reports on your letterhead", "Print the validated report, or share the PDF with the patient and the referring doctor."),
    ("Collection centres and branches", "Samples from every collection centre reach the main lab with patient and test details attached."),
    ("Every desk in one system", "Front desk, phlebotomy, lab technicians and pathologists each see the work that is waiting for them."),
]
LIMS_FAQ = [
    ("What is a LIMS?",
     "A LIMS (laboratory information management system) runs a pathology lab's daily work: patient registration, billing, sample barcodes, results from analysers, validation and reports."),
    ("Can LabNexa LIMS connect to our analysers?",
     "Yes. LabNexa LIMS receives results from lab analysers over standard interfaces such as ASTM and HL7. Tell us your analyser models and we will confirm the set-up."),
    ("Does it print barcode labels for samples?",
     "Yes. Barcode labels are printed at registration, so every tube is matched to the right patient and tests."),
    ("Can we use it across collection centres?",
     "Yes. Collection centres register patients and samples, and the main lab receives them with all details attached."),
    ("Can we try it first?",
     "Yes. Ask for a demo through the form and we will walk you through it and set up a trial for your lab."),
]

RIS_FEATURES = [
    ("Registration and billing", "The front desk registers the patient, books the study and takes payment on one screen."),
    ("DICOM viewer next to the report", "Radiologists read CT, MRI, X-ray and ultrasound images beside the report editor, from the centre or from home."),
    ("Report templates", "Write a template once and reuse it for every study, or start from your existing Word reports."),
    ("Radiologist assignment and availability", "Technicians assign studies to radiologists who are available now, based on their weekly hours."),
    ("Signed reports on your letterhead", "Each branch prints reports on its own letterhead with the radiologist's signature."),
    ("Branches with their own manager", "Every branch has its own staff, test prices and daily collection report."),
    ("A record of every change", "Deleting a patient or study needs a written reason and approval, and stays in the audit log."),
    ("Image storage in the cloud", "Studies are stored in the cloud. Choose how long images are kept for your centre."),
]
RIS_FAQ = [
    ("What is a RIS?",
     "A RIS (radiology information system) runs an imaging centre's work around the scan: registration, billing, worklists, reporting and report delivery. LabNexa RIS also shows the DICOM images next to the report."),
    ("Does LabNexa RIS include PACS and a DICOM viewer?",
     "Yes. Images from your CT, MRI, X-ray and ultrasound machines are stored and opened in the browser next to the report editor."),
    ("Can radiologists report from home?",
     "Yes. LabNexa RIS runs in the browser, so radiologists can open the images and write reports from anywhere with an internet connection."),
    ("Can we use our existing Word report formats?",
     "Yes. You can start a report template from an existing Word report and then reuse it for every study."),
    ("Does it support more than one branch?",
     "Yes. Each branch has its own manager, staff, prices, letterhead and collection report."),
    ("Is there a free trial?",
     "Yes. We set up a free demo account for your centre for a few days so your team can try it."),
]


def build():
    if OUT.exists():
        shutil.rmtree(OUT)
    (OUT / "assets" / "fonts").mkdir(parents=True)
    for f in (ROOT / "assets" / "fonts").glob("*.woff2"):
        shutil.copy(f, OUT / "assets" / "fonts" / f.name)
    for f in (ROOT / "assets").glob("*.*"):
        shutil.copy(f, OUT / "assets" / f.name)
    css = (SRC / "base.css").read_text() + "\n" + (SRC / "extra.css").read_text()
    (OUT / "assets" / "site.css").write_text(css)
    form_js = (SRC / "form.js").read_text()
    contact = (SRC / "contact.html").read_text()

    # Home
    home = head("LIMS & RIS software for diagnostic centres | LabNexa",
                "LIMS software for pathology labs and RIS / PACS software for radiology centres in India. Registration, billing, analyser results, DICOM images and reports.",
                "/", [faq_ld(HOME_FAQ, "/")], og_title="LabNexa | Software for diagnostic centres")
    home += header(home=True) + '<main id="top">' + (SRC / "home-main.html").read_text() + faq_html(HOME_FAQ) + contact + "</main>" + FOOTER
    home += f"<script>{form_js}</script>\n</body>\n</html>\n"
    (OUT / "index.html").write_text(home)

    # Product pages
    for key, name, path, title, desc, h1, lede, kind, color, accent, feats, faq, extra_cta, app in [
        ("LIMS", "LabNexa LIMS", "/lims/",
         "LIMS software for pathology labs in India | LabNexa LIMS",
         "Pathology lab software for India: registration, billing, barcode labels, ASTM / HL7 analyser interfacing, validation and reports, for labs and collection centres.",
         "LIMS software for pathology labs.",
         "LabNexa LIMS runs your lab from sample collection to the validated report, with results coming straight from your analysers. Built for pathology and clinical labs and their collection centres in India.",
         "For pathology and clinical labs", "#54479A", "lims", LIMS_FEATURES, LIMS_FAQ, "", "LabNexa LIMS"),
        ("RIS", "LabNexa RIS", "/ris/",
         "RIS & PACS software for radiology centres | LabNexa RIS",
         "Radiology software for India: registration, billing, DICOM viewer, report templates, radiologist assignment and branch letterheads for imaging centres.",
         "RIS and PACS software for radiology centres.",
         "LabNexa RIS brings registration, billing, DICOM images and reporting for every branch of your imaging centre into one system that runs in the browser.",
         "For radiology and imaging centres", "#2C6E8F", "ris", RIS_FEATURES, RIS_FAQ,
         '<a class="btn btn-line" href="https://ris.labnexa.in">Visit the LabNexa RIS site</a>', "LabNexa RIS"),
    ]:
        app_ld = {"@type": "SoftwareApplication", "@id": SITE + path + "#app", "name": app,
                  "applicationCategory": "BusinessApplication", "applicationSubCategory": "Healthcare software",
                  "operatingSystem": "Web browser", "description": desc, "url": SITE + path,
                  "publisher": {"@id": SITE + "/#org"}, "provider": {"@id": SITE + "/#org"},
                  "areaServed": {"@type": "Country", "name": "India"},
                  "featureList": [t for t, _ in feats]}
        page = head(title, desc, path, [app_ld, breadcrumb(name, path), faq_ld(faq, path)], og_title=title)
        page += header() + f"""<main>
  <section class="hero product-hero" style="--accent:var(--{accent});--accent-soft:var(--{accent}-soft)">
    <div class="wrap">
      <nav class="crumbs" aria-label="Breadcrumb"><a href="/">LabNexa</a> <span aria-hidden="true">/</span> {escape(name)}</nav>
      <div class="kind-line">{escape(kind)}</div>
      <h1>{escape(h1)}</h1>
      <p class="lede">{escape(lede)}</p>
      <div class="ctas">
        <a class="btn btn-accent" href="/?product={key}#contact">Book a free demo</a>
        {extra_cta}
      </div>
    </div>
  </section>

  <section class="band white">
    <div class="wrap sec">
      <div class="sec-head">
        <h2>What {escape(name)} does</h2>
        <p>Every desk in your centre works in the same system, so nothing is written twice.</p>
      </div>
      <div class="feat-grid" style="--accent:var(--{accent});--accent-soft:var(--{accent}-soft)">
{features_html(feats, color)}
      </div>
    </div>
  </section>

  <section class="band">
    <div class="wrap sec team">
      <div class="sec-head">
        <h2>Built on the standards hospitals use.</h2>
        <p>Our team has built integrations for India's national digital health platform and for labs and radiology centres in production.</p>
      </div>
      <div class="standards">
        <div><b>HL7 and FHIR</b><span>Orders and results with hospital and lab systems</span></div>
        <div><b>DICOM</b><span>Worklists, images and PACS for radiology</span></div>
        <div><b>ASTM</b><span>Results straight from lab analysers</span></div>
        <div><b>ABDM</b><span>Experience with India's digital health records and ABHA</span></div>
      </div>
    </div>
  </section>
{faq_html(faq, "Questions about " + name)}
  <section class="contact">
    <div class="wrap sec cta-band">
      <div>
        <h2>See {escape(name)} with your own work.</h2>
        <p class="intro">Book a free demo. We will set up an account for your centre so your team can try it.</p>
      </div>
      <div class="ctas"><a class="btn btn-light" href="/?product={key}#contact">Book a free demo</a>
        <a class="btn btn-ghost" href="mailto:{EMAIL}">{EMAIL}</a></div>
    </div>
  </section>
</main>
""" + FOOTER + "</body>\n</html>\n"
        (OUT / path.strip("/")).mkdir(parents=True, exist_ok=True)
        (OUT / path.strip("/") / "index.html").write_text(page)

    # Crawling
    urls = [("/", "1.0"), ("/ris/", "0.9"), ("/lims/", "0.9")]
    sm = ['<?xml version="1.0" encoding="UTF-8"?>', '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">']
    for u, pr in urls:
        sm.append(f"  <url><loc>{SITE}{u}</loc><lastmod>{TODAY}</lastmod><priority>{pr}</priority></url>")
    sm.append("</urlset>")
    (OUT / "sitemap.xml").write_text("\n".join(sm) + "\n")
    (OUT / "robots.txt").write_text(f"User-agent: *\nAllow: /\n\nSitemap: {SITE}/sitemap.xml\n")
    (OUT / "site.webmanifest").write_text(json.dumps({
        "name": "LabNexa", "short_name": "LabNexa", "start_url": "/", "display": "browser",
        "background_color": "#FAFBFB", "theme_color": "#10212E",
        "icons": [{"src": "/assets/icon-192.png", "sizes": "192x192", "type": "image/png"},
                  {"src": "/assets/logo-512.png", "sizes": "512x512", "type": "image/png"}]}, indent=2))
    if (ROOT / "assets" / "favicon.ico").exists():
        shutil.copy(ROOT / "assets" / "favicon.ico", OUT / "favicon.ico")
    (OUT / "404.html").write_text(head("Page not found | LabNexa", "This page does not exist.", "/404.html", [])
                                  .replace('index, follow, max-image-preview:large', 'noindex')
                                  + header() + '<main><section class="hero"><div class="wrap"><h1>This page does not exist.</h1>'
                                  '<p class="lede">Go to the <a href="/">LabNexa home page</a>, see <a href="/lims/">LIMS</a> or <a href="/ris/">RIS</a>.</p>'
                                  '</div></section></main>' + FOOTER + "</body></html>\n")
    print("Built", OUT)


if __name__ == "__main__":
    build()
