// Guards the Android status-bar (edge-to-edge) setup.
//
// Android 15 (API 35) enforces edge-to-edge for SDK-35 apps: the Capacitor
// WebView starts at y=0 under the transparent status bar, which drew the
// topbar (hamburger, "New bill", "Draft" text) behind the clock. PR #5 tried
// to fix this with Capacitor's android.adjustMarginsForEdgeToEdge + CSS
// env(safe-area-inset-*) padding; the resulting APK (versionCode 1) still
// overlapped. This repo now uses a single mechanism: MainActivity pads the
// content view by the system-bar + display-cutout insets natively and
// consumes them, and the web layer is back to its pre-PR-#5 layout. These
// assertions pin both halves down so neither can silently regress: if the
// Capacitor flag or the safe-area CSS creeps back in alongside MainActivity,
// the insets would be applied twice and the header would sit too low.
//   npm test
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const ROOT = path.join(__dirname, '..');
const read = (...p) => fs.readFileSync(path.join(ROOT, ...p), 'utf8');

/** Every `selector { ... }` body for an exact selector, in source order. */
function ruleBodies(css, selector) {
  const escaped = selector.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const re = new RegExp('(?:^|[},])[ \\t\\r\\n]*' + escaped + '[ \\t\\r\\n]*\\{([^}]*)\\}', 'gm');
  return [...css.matchAll(re)].map((m) => m[1]);
}

test('MainActivity insets the WebView from the status bar natively', () => {
  const java = read('android', 'app', 'src', 'main', 'java', 'com', 'jewellerybill', 'generator', 'MainActivity.java');

  assert.match(java, /class MainActivity extends BridgeActivity/);
  for (const imp of [
    'import androidx.core.graphics.Insets;',
    'import androidx.core.view.ViewCompat;',
    'import androidx.core.view.WindowInsetsCompat;',
  ]) {
    assert.ok(java.includes(imp), 'MainActivity imports ' + imp);
  }

  // The listener must be attached to the window's content view, and only
  // after super.onCreate() has inflated the activity layout; attaching
  // earlier would find a null content view.
  const superIdx = java.search(/super\.onCreate\(savedInstanceState\);/);
  const attachIdx = java.search(/ViewCompat\.setOnApplyWindowInsetsListener\(\s*content\b/);
  assert.ok(superIdx !== -1, 'MainActivity calls super.onCreate(savedInstanceState)');
  assert.ok(java.includes('final View content = findViewById(android.R.id.content);'), 'listener target is android.R.id.content');
  assert.ok(attachIdx !== -1, 'a window-insets listener is set on the content view');
  assert.ok(superIdx < attachIdx, 'the listener is attached after super.onCreate()');

  // Status bars plus notch/cutout are the full set of things to avoid.
  assert.match(java, /WindowInsetsCompat\.Type\.systemBars\(\)\s*\|\s*WindowInsetsCompat\.Type\.displayCutout\(\)/);
  assert.match(java, /view\.setPadding\(\s*insets\.left,\s*insets\.top,\s*insets\.right,\s*insets\.bottom\s*\)/);

  // Returning CONSUMED stops the insets reaching the WebView's own handling,
  // which is what would otherwise double the spacing.
  assert.match(java, /return WindowInsetsCompat\.CONSUMED;/);

  // requestApplyInsets makes the dispatch happen even when the window state
  // did not change after the listener was installed.
  assert.match(java, /ViewCompat\.requestApplyInsets\(content\);/);
});

test('app module depends on androidx.core for the insets APIs', () => {
  // MainActivity needs ViewCompat/WindowInsetsCompat. capacitor-android uses
  // androidx.core internally but does not export it to consumers, so without
  // this explicit dependency the class fails to compile in CI.
  const gradle = read('android', 'app', 'build.gradle');
  assert.match(gradle, /implementation\s+"androidx\.core:core:\$androidxCoreVersion"/);

  const vars = read('android', 'variables.gradle');
  assert.match(vars, /androidxCoreVersion\s*=\s*'[^']+'/);
  assert.match(vars, /targetSdkVersion\s*=\s*35/);
});

test('new print and visual refresh is versioned for Android upgrade', () => {
  const gradle = read('android', 'app', 'build.gradle');
  const code = gradle.match(/versionCode\s+(\d+)/);
  assert.ok(code, 'build.gradle declares a versionCode');
  assert.ok(Number(code[1]) >= 8, 'versionCode must increase for the GoldenBill update');
  assert.match(gradle, /versionName\s+"1\.7"/);
  assert.match(gradle, /applicationId\s+"com\.jewellerybill\.generator"/, 'keep the existing package id so installations update instead of duplicating');
});

test('GoldenBill brand name is used without changing its Android package identity', () => {
  const config = JSON.parse(read('capacitor.config.json'));
  const strings = read('android', 'app', 'src', 'main', 'res', 'values', 'strings.xml');
  const html = read('index.html');
  assert.equal(config.appName, 'GoldenBill');
  assert.equal(config.appId, 'com.jewellerybill.generator');
  assert.ok(strings.includes('<string name="app_name">GoldenBill</string>'));
  assert.match(html, /<title>GoldenBill/);
  assert.ok(html.includes('class="brand-name">GoldenBill</div>'));
});

test('GoldenBill launcher icon includes the invoice and gemstone branding at all densities', () => {
  const icon = read('assets', 'goldenbill-icon.svg');
  assert.match(icon, /GoldenBill/);
  assert.ok(icon.includes('>GB</text>'));
  for (const density of ['mdpi', 'hdpi', 'xhdpi', 'xxhdpi', 'xxxhdpi']) {
    const png = fs.readFileSync(path.join(ROOT, 'android', 'app', 'src', 'main', 'res', `mipmap-${density}`, 'ic_launcher.png'));
    assert.equal(png.subarray(0, 8).toString('hex'), '89504e470d0a1a0a');
    assert.ok(png.length > 1000, `${density} launcher icon is not empty`);
    assert.ok(fs.existsSync(path.join(ROOT, 'android', 'app', 'src', 'main', 'res', `mipmap-${density}`, 'ic_launcher_foreground.png')));
  }
});

test('CI requires the stable signing key before publishing an update APK', () => {
  const workflow = read('.github', 'workflows', 'android.yml');
  const gradle = read('android', 'app', 'build.gradle');
  assert.match(workflow, /GOLDENBILL_SIGNING_KEYSTORE_BASE64/);
  assert.match(workflow, /GOLDENBILL_SIGNING_KEYSTORE_PASSWORD/);
  assert.match(workflow, /if: steps\.signing\.outputs\.enabled == 'true'/);
  assert.match(gradle, /goldenbill-upload\.p12/);
  assert.match(gradle, /signingConfigs\.goldenbillUpload/);
});

test('capacitor config does not enable a second inset mechanism', () => {
  // adjustMarginsForEdgeToEdge + the MainActivity listener would inset twice.
  // (It also demonstrably did nothing for this overlap on the device.)
  const raw = read('capacitor.config.json');
  assert.doesNotMatch(raw, /adjustMarginsForEdgeToEdge/);
  const config = JSON.parse(raw);
  assert.equal(config.android?.adjustMarginsForEdgeToEdge, undefined);
  assert.equal(config.android?.allowMixedContent, false, 'allowMixedContent stays off');
});

test('viewport meta is the plain one (no viewport-fit=cover)', () => {
  // Without viewport-fit=cover the browser keeps its own inset handling and
  // env(safe-area-inset-*) resolves to 0, i.e. the web layout is exactly what
  // it was before PR #5. The APK gets its insets from MainActivity instead.
  const html = read('index.html');
  assert.doesNotMatch(html, /viewport-fit/);
  const meta = html.match(/<meta name="viewport" content="([^"]*)">/);
  assert.ok(meta, 'index.html has a viewport meta tag');
  assert.equal(meta[1], 'width=device-width, initial-scale=1.0');
});

test('app.css has no safe-area padding left over from PR #5', () => {
  const css = read('css', 'app.css');

  // The top inset is now applied natively; a CSS one would double it.
  assert.doesNotMatch(css, /safe-area-inset-top/);
  assert.doesNotMatch(css, /--safe-(top|right|bottom|left)\b/);

  // Only the pre-existing bottom inset for in-browser mobile use remains.
  const envs = [...css.matchAll(/env\(safe-area-inset-[a-z]+/g)];
  assert.equal(envs.length, 1, 'exactly one env(safe-area-inset-*) use stays in app.css');
  assert.match(envs[0][0], /safe-area-inset-bottom/);
  const mobileBar = ruleBodies(css, '.mobile-bar')[0];
  assert.ok(mobileBar, '.mobile-bar base rule found');
  assert.match(mobileBar, /padding: 10px 14px calc\(10px \+ env\(safe-area-inset-bottom\)\);/);

  // Header/sidebar paddings are back to their pre-PR-#5 values.
  assert.match(ruleBodies(css, '.topbar')[0], /padding: 14px 24px;/);
  assert.match(ruleBodies(css, '.sidebar')[0], /padding: 20px 16px;/);
});

test('android theme keeps the bar strips white with dark icons', () => {
  // PR #5 additions we keep: the insets from MainActivity expose the window
  // background in the strips the bars used to occupy; these files make that
  // background white and the status-bar icons dark.
  const colors = read('android', 'app', 'src', 'main', 'res', 'values', 'colors.xml');
  assert.match(colors, /<color name="systemBarBackground">#FFFFFF<\/color>/);

  for (const dir of ['values', 'values-v27']) {
    const styles = read('android', 'app', 'src', 'main', 'res', dir, 'styles.xml');
    const theme = styles.match(/<style name="AppTheme\.NoActionBar"[\s\S]*?<\/style>/);
    assert.ok(theme, dir + '/styles.xml defines AppTheme.NoActionBar');
    assert.match(theme[0], /<item name="android:windowBackground">@color\/systemBarBackground<\/item>/);
    assert.match(theme[0], /<item name="android:windowLightStatusBar">true<\/item>/);
  }

  // windowLightNavigationBar needs API 27+, so it may only live in values-v27.
  const v27 = read('android', 'app', 'src', 'main', 'res', 'values-v27', 'styles.xml');
  assert.match(v27, /<item name="android:windowLightNavigationBar">true<\/item>/);
  const base = read('android', 'app', 'src', 'main', 'res', 'values', 'styles.xml');
  assert.doesNotMatch(base, /windowLightNavigationBar/);
});

test('native launch splash shows Manish portrait credit while GoldenBill starts', () => {
  const activity = read('android', 'app', 'src', 'main', 'java', 'com', 'jewellerybill', 'generator', 'MainActivity.java');
  const portrait = path.join(ROOT, 'android', 'app', 'src', 'main', 'res', 'drawable-nodpi', 'manish_portrait.jpg');
  assert.match(activity, /showCreatorSplash\(content\)/);
  assert.match(activity, /R\.drawable\.manish_portrait/);
  assert.match(activity, /R\.mipmap\.ic_launcher_round/);
  assert.match(activity, /Made by Manish/);
  assert.match(activity, /setDuration\(220\)/);
  assert.match(activity, /2400L/);
  assert.ok(fs.existsSync(portrait), 'compressed creator portrait is bundled as a native splash asset');
});

test('Android backup uses the system picker for Drive or local JSON files', () => {
  const plugin = read('android', 'app', 'src', 'main', 'java', 'com', 'jewellerybill', 'generator', 'DriveBackupPlugin.java');
  const activity = read('android', 'app', 'src', 'main', 'java', 'com', 'jewellerybill', 'generator', 'MainActivity.java');

  assert.match(plugin, /@CapacitorPlugin\(name = "DriveBackup"\)/);
  assert.match(plugin, /import androidx\.activity\.result\.ActivityResult;/);
  assert.match(plugin, /import com\.getcapacitor\.annotation\.ActivityCallback;/);
  assert.match(plugin, /Intent\.ACTION_CREATE_DOCUMENT/);
  assert.match(plugin, /Intent\.ACTION_OPEN_DOCUMENT/);
  assert.match(plugin, /Intent\.ACTION_OPEN_DOCUMENT_TREE/);
  assert.match(plugin, /takePersistableUriPermission/);
  assert.match(plugin, /uploadSyncBackup/);
  assert.match(plugin, /readSyncBackup/);
  assert.match(plugin, /DocumentsContract\.createDocument/);
  assert.match(plugin, /application\/json/);
  assert.match(plugin, /openOutputStream\(uri\)/);
  assert.match(plugin, /openInputStream\(uri\)/);
  assert.match(activity, /registerPlugin\(DriveBackupPlugin\.class\)/);
  assert.doesNotMatch(plugin, /Drive API|googleapis|client_secret/i);
});

test('Android WhatsApp share creates and attaches a PDF with no text payload', () => {
  const plugin = read('android', 'app', 'src', 'main', 'java', 'com', 'jewellerybill', 'generator', 'DriveBackupPlugin.java');
  const app = read('js', 'app.js');
  assert.match(plugin, /Base64\.decode\(base64, Base64\.DEFAULT\)/);
  assert.match(plugin, /Intent\.ACTION_SEND/);
  assert.match(plugin, /send\.setType\("application\/pdf"\)/);
  assert.match(plugin, /Intent\.EXTRA_STREAM/);
  assert.doesNotMatch(plugin, /Intent\.EXTRA_TEXT/);
  assert.match(app, /window\.html2pdf\(\)/);
  assert.match(app, /plugin\.sharePdf\(\{ base64: uri\.substring/);
  assert.match(read('index.html'), /js\/html2pdf\.bundle\.min\.js/);
  assert.match(plugin, /application\/pdf/);
});

test('Android Print uses PrintManager to open the system printer panel', () => {
  const html = read('index.html');
  const app = read('js', 'app.js');
  const plugin = read('android', 'app', 'src', 'main', 'java', 'com', 'jewellerybill', 'generator', 'DriveBackupPlugin.java');
  assert.ok(html.includes('id="printBtn"'));
  assert.ok(html.includes('title="Open the printer dialog"'));
  assert.ok(html.includes('> Print</button>'));
  assert.ok(app.includes("$('#printBtn').addEventListener('click', doPrint);"));
  assert.match(app, /nativePlugin\.printInvoice\(\{ html: html, jobName: jobName, paper: paperKey \}\)/);
  assert.match(plugin, /PrintManager printManager = \(PrintManager\) getActivity\(\)\.getSystemService\(Context\.PRINT_SERVICE\)/);
  assert.match(plugin, /view\.createPrintDocumentAdapter\(jobName\)/);
  assert.match(plugin, /printManager\.print\(jobName, adapter, attributes\)/);
  assert.match(plugin, /PrintAttributes\.MediaSize\.ISO_A4/);
  assert.match(plugin, /PrintAttributes\.MediaSize\.ISO_A5/);
  assert.match(plugin, /80 mm thermal/);
  const printFn = app.slice(app.indexOf('function doPrint()'), app.indexOf("window.addEventListener('afterprint'"));
  assert.match(printFn, /window\.print\(\)/, 'browser print fallback remains available');
});

test('number inputs hide their increment and decrement spinners', () => {
  const css = read('css', 'app.css');
  assert.match(css, /input\[type=number\]::-webkit-inner-spin-button/);
  assert.match(css, /input\[type=number\]::-webkit-outer-spin-button/);
  assert.match(css, /appearance:\s*textfield/);
});

test('JSON export includes the in-progress draft and restore supports older backups', () => {
  const store = read('js', 'store.js');
  assert.match(store, /draft:\s*getDraft\(\)/);
  assert.match(store, /hasOwnProperty\.call\(data, 'draft'\)/);
  assert.match(store, /writeDraftAt\(data\.draft \|\| null, data\.draftUpdatedAt/);
  assert.match(store, /if \(mode === 'sync'\)/);
});

test('android resource XML has no double hyphen inside a comment', () => {
  // The XML spec forbids "--" inside comments and aapt2 fails the build with
  // "The string \"--\" is not permitted within comments". This runs in the Node
  // suite so it is caught before :app:mergeDebugResources ever gets a chance to.
  const roots = [
    path.join(ROOT, 'android', 'app', 'src', 'main', 'res'),
    path.join(ROOT, 'android', 'app', 'src', 'main', 'AndroidManifest.xml'),
  ];
  const files = [];
  const walk = (p) => {
    const st = fs.statSync(p);
    if (st.isFile()) return files.push(p);
    for (const entry of fs.readdirSync(p)) walk(path.join(p, entry));
  };
  roots.forEach(walk);

  const offenders = [];
  for (const file of files.filter((f) => f.endsWith('.xml'))) {
    for (const body of fs.readFileSync(file, 'utf8').matchAll(/<!--([\s\S]*?)-->/g)) {
      if (body[1].includes('--')) offenders.push(path.relative(ROOT, file));
    }
  }
  assert.ok(files.length > 10, 'resource files were actually scanned (' + files.length + ')');
  assert.deepEqual(offenders, []);
});
