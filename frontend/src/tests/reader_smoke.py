"""从 frontend 运行 python src/tests/reader_smoke.py，需本机 Edge、Playwright 和启用 Mock 的 Vite。"""
import os
from playwright.sync_api import sync_playwright, expect

base = os.environ.get("PAPERLARK_PREVIEW", "http://127.0.0.1:5197")
errors = []
playwright = sync_playwright().start()
browser = playwright.chromium.launch(channel="msedge", headless=True)
page = browser.new_page(viewport={"width": 1536, "height": 900})
page.set_default_timeout(12000)
page.on("pageerror", lambda error: errors.append(str(error)))
page.on("console", lambda msg: errors.append(msg.text) if msg.type in ["error", "warning"] else None)
locate = page.locator


def open_reader():
    page.goto(base + "/papers/103/read?page=4")
    page.wait_for_selector('.page[data-page-number="4"] .textLayer span')
    assert page.evaluate("sessionStorage.getItem('paper-reader-demo-started') === '1'")


def click(text):
    page.get_by_text(text, exact=True).first.click()


def back():
    locate('[aria-label="返回论文详情"]').click()


def select_formula(reverse=False):
    # DPO 第 4 页公式 (5) 前后，包含上下标与换行。
    points = page.evaluate("""() => {
      const layer = document.querySelector('.page[data-page-number="4"] .textLayer')
      const spans = [...layer.querySelectorAll('span')]
      const start = spans.find(s => s.textContent.includes("Specifically"))
      const end = spans.find(s => s.textContent.includes("into the preference model"))
      start.scrollIntoView({ block: 'center' })
      const a = start.getBoundingClientRect()
      const b = end.getBoundingClientRect()
      return {
        start: [a.left + 5, a.top + a.height / 2],
        end: [b.left + b.width * 0.42, b.top + b.height / 2],
        top: a.top, bottom: b.bottom, pageBottom: layer.getBoundingClientRect().bottom
      }
    }""")
    start, end = points["start"], points["end"]
    if reverse:
        start, end = end, start
    page.mouse.move(*start)
    page.mouse.down()
    page.mouse.move(*end, steps=15)
    page.mouse.up()
    bar = locate(".selection-actions")
    bar.wait_for()
    box = bar.bounding_box()
    assert box["y"] + box["height"] <= points["pageBottom"]
    if reverse:
        assert 0 < points["top"] - box["y"] - box["height"] < 22
    else:
        assert 0 < box["y"] - points["bottom"] < 22


def check_reader():
    for i, action in enumerate(["翻译", "解释"]):
        select_formula(i > 0)
        locate(".selection-actions").get_by_text(action, exact=True).click()
        expect(locate(".message-assistant")).to_have_count(i + 1)
        expect(locate(".mode-label").last).to_have_text(action)
        print(action, "PASS", flush=True)
    select_formula()
    locate(".selection-actions").get_by_text("提问", exact=True).click()
    expect(locate(".quoted-text")).to_be_visible()
    expect(locate(".message-assistant")).to_have_count(2)
    locate(".quick-ask").click()
    click("生成论文概览")
    expect(locate(".citation")).to_be_visible()
    locate('[aria-label="新建会话"]').click()
    expect(locate(".message-assistant")).to_have_count(0)
    back()
    expect(locate(".overview-source")).to_be_visible()
    locate(".overview-source").click()
    locate(".textLayer span").first.wait_for()
    back()
    locate(".favorite-button").click()
    expect(locate(".favorite-button")).to_have_attribute("aria-pressed", "true")
    tag=locate('[aria-label="添加标签"]')
    tag.fill("偏好学习")
    tag.press("Enter")
    locate(".tag-remove").wait_for()
    click("返回论文库")
    locate(".tag-filter").click()
    click("偏好学习")
    expect(locate(".paper-link")).to_have_count(1)
    click("只看收藏")
    expect(locate(".paper-link")).to_have_count(1)
    print("概览、引用、收藏和标签 PASS", flush=True)
    locate(".paper-link").click()
    click("返回论文库")
    click("比较论文")
    checks = locate("tbody input[type=checkbox]")
    checks.nth(0).check()
    checks.nth(1).check()
    click("比较所选论文")
    locate("#compare-form textarea").fill("两篇论文的核心区别")
    click("开始比较")
    click("重试比较")
    locate(".compare-result .error").wait_for()
    print("比较重试 PASS", flush=True)
    click("关闭")
    locate('[aria-label="课题组"]').click()
    locate(".group-card").first.click()
    locate(".group-link").first.click()
    locate(".discussion textarea").first.fill("@demo_student 请看论文摘要")
    click("发表评论")
    locate(".entry").first.wait_for()
    locate(".rail-profile").click()
    click("退出登录")
    locate('[autocomplete="username"]').fill("demo_student")
    locate('[autocomplete="current-password"]').fill("demo-password")
    click("登录")
    locate(".rail-notification").click()
    locate(".notification-item").first.click()
    expect(locate(".entry.mentioned")).to_be_in_viewport()
    print("导师提及、学生通知跳转 PASS", flush=True)


def check_library():
    select_formula()
    locate(".pdf-scroll").evaluate("el => el.scrollTop -= 255")
    page.wait_for_timeout(180)
    assert 660 < locate(".selection-actions").bounding_box()["y"] < 715
    locate(".pdf-scroll").evaluate("el => el.scrollTop += 325")
    page.wait_for_timeout(180)
    assert 521 < locate(".selection-actions").bounding_box()["y"] < 552
    locate(".selection-actions").get_by_text("摘录", exact=True).click()
    excerpt = locate(".editor-fields textarea").input_value()
    assert "the logarithm" in excerpt and "preference model" in excerpt
    click("保存笔记")
    with page.expect_download() as file:
        locate('[aria-label="导出个人记录"]').click()
    assert file.value.suggested_filename.endswith(".md")
    assert excerpt in file.value.path().read_text(encoding="utf8")
    print("滚动、摘录、导出 PASS", flush=True)
    back()
    click("返回论文库")
    locate('[href="/notes"]').first.click()
    expect(locate(".note-group").first).to_be_visible()
    locate('[href="/papers"]').first.click()
    for w in [390, 820, 1366]:
        page.set_viewport_size({"width":w, "height":850})
        page.wait_for_timeout(350)
        assert page.evaluate("document.documentElement.scrollWidth<=innerWidth")
    print("笔记列表、首页宽度 PASS", flush=True)
    click("上传论文")
    locate('input[type="file"]').set_input_files('src/mock/papers/2305.18290v1.pdf')
    locate('.pdf-selected').wait_for()
    expect(locate(".metadata-status")).to_contain_text("已填入")
    click("添加到论文库")
    locate(".detail h1").wait_for()
    print("上传 PASS", flush=True)


try:
    open_reader()
    check_reader()
    page.evaluate("sessionStorage.clear()")
    open_reader()
    check_library()
    assert not errors, errors
finally:
    browser.close()
    playwright.stop()
