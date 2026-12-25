"""Optional browser acceptance test. Run only against a disposable local database."""
import os
from uuid import uuid4
from playwright.sync_api import sync_playwright, expect

url = os.getenv("TEST_URL", "http://127.0.0.1:8080")
out = os.environ.get("TEST_ARTIFACTS")
suffix = uuid4().hex[:8]
password = "Viva-" + suffix + "aj4"

with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=os.getenv("CHROMIUM_BIN"))
    page = browser.new_page(viewport={"width": 1400, "height": 950})
    page.set_default_timeout(4500)
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    page.on("response", lambda response: errors.append(response.url) if response.status >= 400 else None)

    def snapshot(name):
        if out:
            page.screenshot(path=f"{out}/{name}.png", full_page=True)
        assert page.evaluate("document.documentElement.scrollWidth <= innerWidth"), name

    def field(name, value):
        page.locator('[name="' + name + '"]').fill(value)

    def submit():
        page.locator(".fields button").first.click()

    def member(role):
        email = role + suffix + "@example.test"
        page.goto(url + "/register")
        field("name", "Demo " + role)
        field("email", email)
        field("password", password)
        page.select_option("select", role.upper())
        submit()
        expect(page).to_have_url(url + "/login?created")
        field("email", email)
        field("password", password)
        submit()
        expect(page).to_have_url(url + "/dashboard")
        return email

    def logout():
        page.get_by_role("button", name="Sign out").click()

    try:
        page.goto(url)
        snapshot("home")
        page.get_by_text("AC-1001", exact=True).first.click()
        expect(page.get_by_text("Hash chain verified")).to_be_visible()
        snapshot("journey")
        for path, name in [("/", "mobile"), ("/trace/AC-1001","mobile-journey"), ("/register","mobile-form")]:
            page.set_viewport_size({"width":375,"height":810})
            page.goto(url+path)
            snapshot(name)
        page.set_viewport_size({"width":1280,"height":860})
        retailer = member("retailer")
        logout()
        carrier = member("distributor")
        logout()
        member("farmer")
        page.get_by_text("Register batch", exact=True).click()
        field("crop","Sugarcane")
        field("origin","Baramati, Maharashtra")
        field("quantity","1750.50")
        submit()
        expect(page.get_by_text("Hash chain verified")).to_be_visible()
        trace = page.url
        snapshot("new-batch")
        for recipient in (carrier, retailer):
            page.select_option("#event-type","HANDOFF")
            field("recipient", recipient)
            field("location","Pune")
            submit()
            expect(page.locator("#add")).to_have_count(0)
            expect(page.get_by_text("Hash chain verified")).to_be_visible()
            logout()
            page.goto(url+"/login")
            field("email",recipient)
            field("password",password)
            submit()
            snapshot("dashboard")
            page.get_by_text("Sugarcane", exact=True).click()
            expect(page).to_have_url(trace)
            if recipient == carrier:
                field("location", "Hadapsar")
                submit()
                expect(page.get_by_text("In transit", exact=True)).to_be_visible()
        page.select_option("#event-type","DELIVERED")
        field("location", "Kothrud, Pune")
        submit()
        expect(page.locator(".status")).to_have_text("Delivered")
        logout()
        png = page.request.get(trace+"/qr.png").body()
        page.goto(url+"/scan")
        page.set_input_files("input[type=file]", {"name":"label.png","mimeType":"image/png","buffer":png})
        submit()
        expect(page).to_have_url(trace)
        expect(page.locator(".timeline li")).to_have_count(5)
        expect(page.get_by_text("Hash chain verified")).to_be_visible()
        assert not errors, errors
        print("Browser smoke test passed",trace.split("/")[-1])
    except Exception:
        print(page.url, page.locator("body").inner_text()[:1000], errors)
        if out:
            page.screenshot(path=f"{out}/failed.png",full_page=True)
        raise
    finally:
        browser.close()
