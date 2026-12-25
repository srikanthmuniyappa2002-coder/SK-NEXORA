"""Exercise the real bundled interface with a deterministic Android bridge. No network requests."""
import os, json, base64, mimetypes, sys, tempfile
from pathlib import Path
from playwright.sync_api import sync_playwright
root = Path(__file__).resolve().parents[1] / 'assets'
def run():
    output=Path(sys.argv[1]) if len(sys.argv)>1 else Path(tempfile.mkdtemp())
    output.mkdir(parents=True,exist_ok=True)
    with sync_playwright() as driver:
        browser=driver.chromium.launch(headless=True,executable_path=os.environ.get('CHROME'),args=['--no-sandbox','--disable-dev-shm-usage'])
        page=browser.new_page(viewport={'width':393,'height':852}, timezone_id='Asia/Kolkata',device_scale_factor=1, is_mobile=True,has_touch=True)
        page.set_default_timeout(4200)
        exceptions=[]
        page.on('pageerror',lambda e:exceptions.append(str(e)))
        def route(r):
            name=r.request.url.removeprefix('https://nexora.invalid/')
            file=root/name
            if file.is_file() and file.resolve().is_relative_to(root):
                r.fulfill(path=str(file),content_type=mimetypes.guess_type(name)[0] or 'application/octet-stream')
            else:r.abort()
        page.route('**/*',route)
        cat=(root/'models.json').read_text()
        page.add_init_script("""
        window.calls=[];window.saved={};window.statusMock={items:"""+cat+""",sizes:[-1,0,0,0,0],ram:5.4e9,total:12e9,disk:58e9,native:true,heat:0,battery:80,bundled:true};
        window.Nexora={call(id,type,raw){
         let data=JSON.parse(raw),a=true;calls.push({type,data});
         if(type==='get')a=saved;
         if(type==='save')saved=data;
         if(type==='status')a=window.statusMock;
         if(type==='security')a={lock:false,hide:true,screens:true};
         if(type==='run')a={text:'This is a test answer.',reason:0};
         if(type==='news')a=[{title:'Test article',date:'2026',url:'https://example.org'}];
         setTimeout(()=>nx('ok',id,a),1);
        }};""")
        page.goto('https://nexora.invalid/index.html')
        page.wait_for_function('window.calls.some(c=>c.type==="ready")')
        def shot(name):page.screenshot(path=output/(name+'.png'),animations='disabled')
        def click(command):page.locator('[data-go="'+command+'"]:visible').last.click()
        js=page.evaluate
        def act(code):js('execute("'+code+'")')
        def send(q):page.fill('#input',q);click('send')
        assert 'Srikanth' in page.inner_text('#salute')
        assert 'Lite' in page.inner_text('#foot')
        shot('home')
        page.locator('#input').press_sequentially('Plese ')
        assert page.input_value('#input')=='Please '
        page.locator('#input').press('Backspace')
        assert page.input_value('#input')=='Plese '
        page.fill('#input','')
        assert js("p.level===0 && best()===0")
        click('modes');shot('modes')
        assert all(s in page.inner_text('#sheet') for s in ['SK Think','SK Vision','SK Connect'])
        click('close');click('drawer');shot('drawer');click('settings');shot('settings')
        click('backup');shot('backup');click('close')
        click('models');shot('models');click('close')
        send('40:00 - 38:11')
        assert '1h 49m' in page.inner_text('#log')
        click('new');send('6hr:50mins + 1hr:10mins')
        assert '8h 00m' in page.inner_text('#log')
        click('new');send('20% of 30000')
        assert '6000' in page.inner_text('#log')
        click('new');send('/shift')
        page.fill('#pre','4:50');page.fill('#weekly','32:00');page.fill('#clock','00:10')
        click('shiftRun')
        assert '3:20' in page.inner_text('#log')
        shot('shift')
        click('copy:1');click('branch:1')
        assert js("current.title.startsWith('Branch')")
        click('share:1');shot('export')
        for x in ('pptx','docx','xlsx'):
            act('export:'+x)
            data=js("calls.filter(i=>i.type==='export').pop().data.data")
            (output/('test.'+x)).write_bytes(base64.b64decode(data))
        act('new');send('latest news in India')
        assert js("activePanel==='network' && !calls.some(c=>c.type==='news')")
        shot('connect')
        click('close');click('temporary');click('confirm')
        n=js('saved.chats.length')
        send('Draft a short email requesting leave tomorrow')
        page.locator(".answer").wait_for()
        assert js('temporary && saved.chats.length')==n
        assert js("calls.filter(c=>c.type==='run').pop().data.i") == 0
        act('new')
        js('clearTimeout(toastTimer);document.getElementById("snack").hidden=true')
        for name in ['tools','personality','appearance','memory','security','private','bridge','about','library','plus']:
            act(name);assert js('activePanel'),name
            shot(name);act('close')
        # The document and image processing paths use real local files in the browser.
        demo=browser.new_page()
        demo.set_content('<p>Document total 537</p>')
        sample=base64.b64encode(demo.pdf()).decode()
        demo.close()
        assert '537' in js('async data => (await analyse({name:"source.pdf",data})).text',sample)
        logo=base64.b64encode((root/'logo.webp').read_bytes()).decode()
        assert js('async data => (await jpeg(await analyse({name:"source.webp",data}),data)).length>1200',logo)
        page.set_viewport_size({'width':320,'height':550})
        shot('compact');assert js('document.body.scrollWidth<=innerWidth')
        assert not exceptions,exceptions
        print('Home, six modes, chat, calculator, shift, branch, exports, search consent, temporary mode, Lite routing and settings passed.')
        browser.close()
if __name__=='__main__':run()
