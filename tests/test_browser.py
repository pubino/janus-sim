import threading
import unittest
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from playwright.sync_api import (
    Browser,
    BrowserContext,
    Page,
    Playwright,
    expect,
    sync_playwright,
)

BUILD = Path(__file__).resolve().parents[1] / "build"


class BrowserTest(unittest.TestCase):
    server: ThreadingHTTPServer
    thread: threading.Thread
    playwright: Playwright
    browser: Browser
    context: BrowserContext
    page: Page

    @classmethod
    def setUpClass(cls) -> None:
        if not (BUILD / "site/index.html").is_file():
            raise RuntimeError("Build the site before running browser tests.")
        # Serve from a subdirectory to match a GitHub project Pages URL.
        cls.server = ThreadingHTTPServer(
            ("127.0.0.1", 0), partial(SimpleHTTPRequestHandler, directory=BUILD)
        )
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()
        cls.addClassCleanup(cls.server.server_close)
        cls.addClassCleanup(cls.thread.join, 5)
        cls.addClassCleanup(cls.server.shutdown)
        cls.playwright = sync_playwright().start()
        cls.addClassCleanup(cls.playwright.stop)
        cls.browser = cls.playwright.chromium.launch()
        cls.addClassCleanup(cls.browser.close)

    def setUp(self) -> None:
        self.context = self.browser.new_context()
        self.addCleanup(self.context.close)
        self.page = self.context.new_page()
        self.base_url = f"http://127.0.0.1:{self.server.server_port}/site/"

    def test_original_presets_step_modes_and_centering(self) -> None:
        self.page.goto(self.base_url)
        step = self.page.get_by_role("button", name="Step", exact=True)
        expect(step).to_be_enabled(timeout=45_000)
        chart = self.page.locator("#plot")
        instance = self.page.get_by_label("Instance")
        expect(instance.locator("option")).to_have_count(22)
        expect(instance).to_have_value("ephemeris Epimetheus/Janus")
        center = self.page.get_by_label("Center on")
        expect(center.locator("option:checked")).to_have_text("Janus")
        expect(self.page.locator("#date")).to_contain_text("2006")
        expect(self.page.locator("#energy")).not_to_have_text("—")

        initial = chart.evaluate("(canvas) => canvas.toDataURL()")
        step.click()
        expect(self.page.locator("#step-number")).to_have_text("1")
        expect(self.page.locator("#time")).to_have_text("0.0000100000")
        self.assertNotEqual(chart.evaluate("(canvas) => canvas.toDataURL()"), initial)

        self.page.get_by_label("Integrator").select_option("hermite")
        expect(step).to_be_enabled()
        self.page.get_by_label("Step mode").select_option("variable")
        expect(self.page.get_by_label("Step size or scale")).to_have_value("0.01")
        step.click()
        expect(self.page.locator("#step-number")).to_have_text("1")
        expect(self.page.locator("#time")).not_to_have_text("0.0000100000")
        self.page.get_by_label("Initial velocities").check()
        expect(self.page.get_by_label("Initial velocities")).to_be_checked()
        center.select_option(label="Saturn")

        instance.select_option("Saturn/Janus")
        expect(step).to_be_enabled()
        count = self.page.get_by_label("Bodies")
        count.fill("34")
        count.press("Tab")
        expect(center.locator("option")).to_have_count(35)
        step.click()
        expect(self.page.locator("#step-number")).to_have_text("1")
        self.page.set_viewport_size({"width": 390, "height": 844})
        self.assertTrue(
            self.page.evaluate("document.documentElement.scrollWidth <= innerWidth")
        )

    def test_runtime_failure_shows_retry(self) -> None:
        self.page.route("**/vendor/pyodide.js", lambda route: route.abort())
        self.page.goto(self.base_url)
        expect(self.page.get_by_role("alert")).to_contain_text("Python could not load")
        expect(self.page.get_by_role("button", name="Reload")).to_be_visible()
