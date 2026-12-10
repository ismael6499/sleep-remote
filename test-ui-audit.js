const fs = require('fs');
const path = require('path');

function extractStrings(xmlPath) {
    const content = fs.readFileSync(xmlPath, 'utf8');
    const keys = new Set();
    const re = /<string\s+name="([^"]+)"/g;
    let m;
    while ((m = re.exec(content)) !== null) {
        keys.add(m[1]);
    }
    return keys;
}

function auditModule(modName) {
    const base = path.join(__dirname, modName, 'src', 'main');
    const enPath = path.join(base, 'res', 'values', 'strings.xml');
    const esPath = path.join(base, 'res', 'values-es', 'strings.xml');

    const enKeys = extractStrings(enPath);
    const esKeys = extractStrings(esPath);

    const missingInEs = [...enKeys].filter(k => !esKeys.has(k));
    const extraInEs = [...esKeys].filter(k => !enKeys.has(k));

    if (missingInEs.length > 0 || extraInEs.length > 0) {
        throw new Error(`[${modName}] String parity failed. Missing in ES: ${missingInEs.join(',')}; Extra in ES: ${extraInEs.join(',')}`);
    }

    const layoutDir = path.join(base, 'res', 'layout');
    const layoutIds = new Set();
    const hardcoded = [];
    for (const file of fs.readdirSync(layoutDir)) {
        if (!file.endsWith('.xml')) continue;
        const xml = fs.readFileSync(path.join(layoutDir, file), 'utf8');
        let idMatch;
        const idRe = /android:id="@\+id\/([^"]+)"/g;
        while ((idMatch = idRe.exec(xml)) !== null) {
            layoutIds.add(idMatch[1]);
        }
        const textRe = /android:(?:text|hint|contentDescription)="([^"]+)"/g;
        let tMatch;
        while ((tMatch = textRe.exec(xml)) !== null) {
            const val = tMatch[1];
            if (!val.startsWith('@string/')) {
                hardcoded.push(`${file}: ${val}`);
            }
        }
    }

    if (hardcoded.length > 0) {
        throw new Error(`[${modName}] Hardcoded XML strings found:\n${hardcoded.join('\n')}`);
    }

    const javaRoot = path.join(base, 'java');
    const missingIds = [];
    const missingStrings = [];
    function scanJava(dir) {
        for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
            const full = path.join(dir, entry.name);
            if (entry.isDirectory()) scanJava(full);
            else if (entry.name.endsWith('.java')) {
                const src = fs.readFileSync(full, 'utf8');
                const rIdRe = /R\.id\.([a-zA-Z0-9_]+)/g;
                let m;
                while ((m = rIdRe.exec(src)) !== null) {
                    if (!layoutIds.has(m[1])) {
                        missingIds.push(`${entry.name}: R.id.${m[1]}`);
                    }
                }
                const rStrRe = /R\.string\.([a-zA-Z0-9_]+)/g;
                let s;
                while ((s = rStrRe.exec(src)) !== null) {
                    if (!enKeys.has(s[1])) {
                        missingStrings.push(`${entry.name}: R.string.${s[1]}`);
                    }
                }
            }
        }
    }
    scanJava(javaRoot);

    if (missingIds.length > 0) {
        throw new Error(`[${modName}] Missing R.id references in XML layouts:\n${missingIds.join('\n')}`);
    }
    if (missingStrings.length > 0) {
        throw new Error(`[${modName}] Missing R.string references in strings.xml:\n${missingStrings.join('\n')}`);
    }

    console.log(`[PASS] ${modName}: ${enKeys.size} EN/ES strings matched, ${layoutIds.size} layout IDs verified, 0 hardcoded strings.`);
}

function auditWearThemeAndRoot() {
    const themePath = path.join(__dirname, 'wear', 'src', 'main', 'res', 'values', 'themes.xml');
    const themeXml = fs.readFileSync(themePath, 'utf8');
    if (!themeXml.includes('android:windowSwipeToDismiss">false')) {
        throw new Error('[wear] Theme must set android:windowSwipeToDismiss to false');
    }

    const layoutPath = path.join(__dirname, 'wear', 'src', 'main', 'res', 'layout', 'activity_wear_main.xml');
    const layoutXml = fs.readFileSync(layoutPath, 'utf8').trim();
    if (!layoutXml.includes('<androidx.wear.widget.SwipeDismissFrameLayout')) {
        throw new Error('[wear] Root layout must use androidx.wear.widget.SwipeDismissFrameLayout');
    }
    console.log('[PASS] wear navigation config: windowSwipeToDismiss=false and SwipeDismissFrameLayout root verified.');
}

function auditPhoneNavigationConfig() {
    const layoutPath = path.join(__dirname, 'app', 'src', 'main', 'res', 'layout', 'activity_main.xml');
    const layoutXml = fs.readFileSync(layoutPath, 'utf8');
    const requiredScreens = [
        'screen_home',
        'screen_alarms',
        'screen_timers',
        'screen_white_noise',
        'screen_create_alarm',
        'screen_settings'
    ];
    for (const id of requiredScreens) {
        if (!layoutXml.includes(`android:id="@+id/${id}"`)) {
            throw new Error(`[app] Missing expected screen container: ${id}`);
        }
    }

    const mainJava = fs.readFileSync(
        path.join(__dirname, 'app', 'src', 'main', 'java', 'com', 'nitsutech', 'sleepremote', 'ui', 'MainActivity.java'),
        'utf8'
    );
    if (!mainJava.includes('OnBackPressedCallback') || !mainJava.includes('backStack')) {
        throw new Error('[app] MainActivity must implement OnBackPressedDispatcher + backStack navigation');
    }
    console.log('[PASS] app navigation config: 6 screens & OnBackPressedCallback back-stack verified.');
}

auditModule('app');
auditModule('wear');
auditWearThemeAndRoot();
auditPhoneNavigationConfig();
console.log('ALL VIRTUAL DOM & i18n AUDITS PASSED.');
