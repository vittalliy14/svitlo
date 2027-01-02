"""Daily price check for app/src/main/assets/stations.json, run by .github/workflows/prices.yml.

A price is changed only when the page answers and the numbers look sane; otherwise the old
price and its date stay. robots.txt is respected and the script says who it is.
"""
import datetime, html, json, re, statistics, time, urllib.request, urllib.robotparser

FILE = "app/src/main/assets/stations.json"
AGENT = "XSvitlo-price-check/1.0 (+https://github.com/vittalliy14/svitlo)"


def get(url):
    request = urllib.request.Request(url, headers={"User-Agent": AGENT})
    with urllib.request.urlopen(request, timeout=30) as answer:
        return answer.read(5 * 1024 * 1024).decode(answer.headers.get_content_charset() or "utf-8", "replace")


def number(text):
    digits = re.sub(r"\D", "", str(text).split(".")[0])
    return int(digits) if digits else None


def read_prices(page):
    """(lowest, highest, shop offers) found on a product page, or None."""
    text = html.unescape(re.sub(r"<[^>]+>", " ", re.sub(r"(?s)<(script|style).*?</\1>", " ", page)))
    text = re.sub(r"\s+", " ", text.replace("\xa0", " "))
    low = high = None
    found = re.search(r'"lowPrice"\s*:\s*"?([\d.]+)"?', page), re.search(r'"highPrice"\s*:\s*"?([\d.]+)"?', page)
    if found[0] and found[1]:
        low, high = number(found[0][1]), number(found[1][1])
    else:
        found = re.search(r"(?:від|от) (\d[\d ]{2,9}) ?до (\d[\d ]{2,9}) ?грн", text)
        if found:
            low, high = number(found[1]), number(found[2])
    if not low or not high:
        return None
    offers = [number(x) for x in re.findall(r"(\d{1,3}(?: \d{3})+) ?грн", text)]
    return low, high, [x for x in offers if x and low <= x <= high]


def main():
    data = json.load(open(FILE, encoding="utf-8"))
    today = datetime.date.today().isoformat()
    robots = {}
    changed = 0
    for station in data["stations"]:
        url = station.get("priceSource", "")
        name = station["name"]
        if not url.startswith("https://ek.ua/"):
            continue
        try:
            if "ek.ua" not in robots:
                parser = urllib.robotparser.RobotFileParser()
                parser.parse(get("https://ek.ua/robots.txt").splitlines())
                robots["ek.ua"] = parser
            if not robots["ek.ua"].can_fetch(AGENT, url):
                print(name, "- robots.txt does not allow this page")
                continue
            found = read_prices(get(url))
            time.sleep(5)
            if not found:
                print(name, "- no price found on the page")
                continue
            low, high, offers = found
            # Without enough single offers the typical price stays, moved into the new range.
            typical = int(round(statistics.median(offers), -2)) if len(offers) >= 5 else station["price"]
            typical = min(max(typical, low), high)
            old = station["price"]
            if not (low <= high and old / 1.6 <= typical <= old * 1.6):
                print(name, "- numbers look wrong, kept:", low, typical, high)
                continue
            station.update(price=typical, priceLow=low, priceHigh=high, priceDate=today)
            changed += 1
            print(name, "-", low, typical, high, "offers:", len(offers))
        except Exception as error:
            print(name, "- not checked:", error)
    if changed:
        data["updated"] = today
        with open(FILE, "w", encoding="utf-8") as out:
            json.dump(data, out, ensure_ascii=False, indent=1)
    print("updated:", changed, "of", len(data["stations"]))


if __name__ == "__main__":
    main()
