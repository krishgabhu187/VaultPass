package com.vaultpass.app;

import android.app.PendingIntent;
import android.app.assist.AssistStructure;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.service.autofill.AutofillService;
import android.service.autofill.Dataset;
import android.service.autofill.FillCallback;
import android.service.autofill.FillContext;
import android.service.autofill.FillRequest;
import android.service.autofill.FillResponse;
import android.service.autofill.SaveCallback;
import android.service.autofill.SaveInfo;
import android.service.autofill.SaveRequest;
import android.view.autofill.AutofillId;
import android.view.autofill.AutofillValue;
import android.widget.RemoteViews;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Native Android AutofillService registered in System Settings -> Autofill / Preferred service. */
public class VaultAutofillService extends AutofillService {
    private static final AtomicInteger NEXT_REQ_CODE =
            new AtomicInteger(1000 + new SecureRandom().nextInt(1_000_000));

    @Override
    public void onFillRequest(FillRequest request, CancellationSignal cancellationSignal, FillCallback callback) {
        if (cancellationSignal != null && cancellationSignal.isCanceled()) {
            return;
        }
        List<FillContext> contexts = request.getFillContexts();
        if (contexts == null || contexts.isEmpty()) {
            callback.onSuccess(null);
            return;
        }
        AssistStructure structure = contexts.get(contexts.size() - 1).getStructure();
        AutofillParser parsed = AutofillParser.parse(structure);
        // Support 2-step login flows (email/username on an earlier screen, password on the last screen)
        if (parsed.usernameValue.isEmpty() && contexts.size() > 1) {
            for (int i = contexts.size() - 2; i >= 0; i--) {
                AutofillParser prev = AutofillParser.parse(contexts.get(i).getStructure());
                if (parsed.webDomain.isEmpty() && !prev.webDomain.isEmpty()) {
                    parsed.webDomain = prev.webDomain;
                }
                if (!prev.usernameValue.isEmpty()) {
                    parsed.usernameValue = prev.usernameValue;
                    break;
                }
            }
        }

        // Never autofill inside VaultPass itself
        if (getPackageName().equals(parsed.packageName)) {
            callback.onSuccess(null);
            return;
        }

        boolean manual = (request.getFlags() & FillRequest.FLAG_MANUAL_REQUEST) != 0;
        if (!parsed.hasLoginFields()) {
            // If user explicitly tapped "Autofill" on a focused field, still offer picker for focused field
            if (manual && !parsed.focusedIds.isEmpty()) {
                parsed.usernameId = parsed.focusedIds.get(0);
            } else {
                callback.onSuccess(null);
                return;
            }
        }

        FillResponse.Builder response = new FillResponse.Builder();
        boolean unlocked = VaultSession.isUnlocked(this);
        boolean addedAny = false;

        try {
            if (!unlocked) {
                // Vault is locked -> return single unlock auth dataset (zero credential leakage)
                if (CryptoStore.vaultExists(this)) {
                    RemoteViews rv = buildItemView(this,
                            Lang.tr(this, "Unlock VaultPass", "वॉल्टपास अनलॉक करें", "વૉલ્ટપાસ અનલૉક કરો"),
                            Lang.tr(this, "Tap to unlock & autofill", "अनलॉक और ऑटोफ़िल के लिए टैप करें", "અનલૉક અને ઓટોફિલ માટે ટૅપ કરો"));
                    IntentSender sender = buildAuthSender(this, AutofillAuthActivity.MODE_UNLOCK,
                            parsed.packageName, parsed.webDomain, parsed.usernameId, parsed.passwordId);
                    Dataset.Builder ds = new Dataset.Builder(rv);
                    ds.setAuthentication(sender);
                    attachPlaceholderValues(ds, parsed);
                    response.addDataset(ds.build());
                    addedAny = true;
                }
            } else {
                // Matched entries for this app/website
                List<VaultEntry> matches = VaultSession.findMatches(this, parsed.packageName, parsed.webDomain);
                int limit = Math.min(matches.size(), 5);
                for (int i = 0; i < limit; i++) {
                    VaultEntry e = matches.get(i);
                    Dataset ds = buildEntryDataset(this, e, parsed.usernameId, parsed.passwordId);
                    if (ds != null) {
                        response.addDataset(ds);
                        addedAny = true;
                    }
                }
                // Always provide a picker so user can choose any other saved login
                RemoteViews pickerRv = buildItemView(this,
                        Lang.tr(this, "Choose from VaultPass…", "वॉल्टपास से चुनें…", "વૉલ્ટપાસમાંથી પસંદ કરો…"),
                        Lang.tr(this, "Pick any saved login", "कोई भी सेव किया लॉगिन चुनें", "કોઈપણ સેવ કરેલું લૉગિન પસંદ કરો"));
                IntentSender pickerSender = buildAuthSender(this, AutofillAuthActivity.MODE_PICK,
                        parsed.packageName, parsed.webDomain, parsed.usernameId, parsed.passwordId);
                Dataset.Builder pickerDs = new Dataset.Builder(pickerRv);
                pickerDs.setAuthentication(pickerSender);
                attachPlaceholderValues(pickerDs, parsed);
                response.addDataset(pickerDs.build());
                addedAny = true;
            }

            // Attach SaveInfo when a password field is present so Android prompts to save new logins
            if (parsed.passwordId != null) {
                int saveTypes = SaveInfo.SAVE_DATA_TYPE_PASSWORD;
                SaveInfo.Builder si;
                if (parsed.usernameId != null) {
                    saveTypes |= SaveInfo.SAVE_DATA_TYPE_USERNAME;
                    si = new SaveInfo.Builder(saveTypes, new AutofillId[]{parsed.passwordId});
                    si.setOptionalIds(new AutofillId[]{parsed.usernameId});
                } else {
                    si = new SaveInfo.Builder(saveTypes, new AutofillId[]{parsed.passwordId});
                }
                if (VaultEntry.isBrowserPackage(parsed.packageName)) {
                    si.setFlags(SaveInfo.FLAG_SAVE_ON_ALL_VIEWS_INVISIBLE);
                }
                response.setSaveInfo(si.build());
            }

            if (!addedAny && parsed.passwordId == null) {
                callback.onSuccess(null);
                return;
            }
            callback.onSuccess(response.build());
        } catch (Throwable t) {
            callback.onSuccess(null);
        }
    }

    @Override
    public void onSaveRequest(SaveRequest request, SaveCallback callback) {
        List<FillContext> contexts = request.getFillContexts();
        if (contexts == null || contexts.isEmpty()) {
            callback.onSuccess();
            return;
        }
        AssistStructure structure = contexts.get(contexts.size() - 1).getStructure();
        AutofillParser parsed = AutofillParser.parse(structure);
        // Support 2-step login flows (email/username on an earlier screen, password on the last screen)
        if (parsed.usernameValue.isEmpty() && contexts.size() > 1) {
            for (int i = contexts.size() - 2; i >= 0; i--) {
                AutofillParser prev = AutofillParser.parse(contexts.get(i).getStructure());
                if (parsed.webDomain.isEmpty() && !prev.webDomain.isEmpty()) {
                    parsed.webDomain = prev.webDomain;
                }
                if (!prev.usernameValue.isEmpty()) {
                    parsed.usernameValue = prev.usernameValue;
                    break;
                }
            }
        }

        if (getPackageName().equals(parsed.packageName) || parsed.passwordValue.isEmpty()) {
            callback.onSuccess();
            return;
        }

        String title = resolveFriendlyTitle(this, parsed.packageName, parsed.webDomain);
        String savePkg = VaultEntry.isBrowserPackage(parsed.packageName) ? "" : parsed.packageName;
        VaultSession.PendingSave draft = new VaultSession.PendingSave(
                title, parsed.usernameValue, parsed.passwordValue, parsed.webDomain, savePkg);

        if (VaultSession.isUnlocked(this)) {
            try {
                VaultSession.upsertFromAutofill(this, draft);
                callback.onSuccess();
            } catch (Exception e) {
                callback.onFailure(Lang.tr(this, "Could not save to VaultPass", "वॉल्टपास में सेव नहीं हो सका", "વૉલ્ટપાસમાં સેવ ન થઈ શક્યું"));
            }
        } else if (CryptoStore.vaultExists(this)) {
            // Keep in memory + hardware-encrypted prefs (5-min TTL) and prompt user to unlock
            VaultSession.setPendingSave(this, draft);
            NotificationHelper.postPendingSaveNotification(this, title);
            if (Build.VERSION.SDK_INT >= 28) {
                Intent intent = new Intent(this, AutofillAuthActivity.class);
                intent.putExtra(AutofillAuthActivity.EXTRA_MODE, AutofillAuthActivity.MODE_SAVE);
                intent.putExtra(AutofillAuthActivity.EXTRA_PACKAGE, savePkg);
                intent.putExtra(AutofillAuthActivity.EXTRA_DOMAIN, parsed.webDomain);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
                int reqId = NEXT_REQ_CODE.incrementAndGet();
                PendingIntent pi = PendingIntent.getActivity(this, reqId, intent, flags);
                callback.onSuccess(pi.getIntentSender());
            } else {
                callback.onSuccess();
            }
        } else {
            callback.onSuccess();
        }
    }

    public static Dataset buildEntryDataset(Context ctx, VaultEntry e, AutofillId userId, AutofillId passId) {
        if (userId == null && passId == null) return null;
        RemoteViews rv = buildItemView(ctx, e.title, e.displaySubtitle());
        Dataset.Builder ds = new Dataset.Builder(rv);
        boolean setAny = false;
        if (userId != null && e.username != null && !e.username.isEmpty()) {
            ds.setValue(userId, AutofillValue.forText(e.username), rv);
            setAny = true;
        }
        if (passId != null && e.password != null && !e.password.isEmpty()) {
            ds.setValue(passId, AutofillValue.forText(e.password), rv);
            setAny = true;
        }
        // Never dump a password into a plaintext username/email field (e.g., 2-step email page)
        try {
            return setAny ? ds.build() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public static RemoteViews buildItemView(Context ctx, String title, String subtitle) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.autofill_item);
        rv.setTextViewText(R.id.af_title, title == null ? "VaultPass" : title);
        rv.setTextViewText(R.id.af_subtitle, subtitle == null ? "" : subtitle);
        return rv;
    }

    private static void attachPlaceholderValues(Dataset.Builder ds, AutofillParser parsed) {
        List<AutofillId> ids = new ArrayList<>();
        if (parsed.usernameId != null) ids.add(parsed.usernameId);
        if (parsed.passwordId != null) ids.add(parsed.passwordId);
        for (AutofillId id : ids) {
            ds.setValue(id, AutofillValue.forText(""));
        }
    }

    private static IntentSender buildAuthSender(
            Context ctx, int mode, String pkg, String domain, AutofillId userId, AutofillId passId) {
        int reqId = NEXT_REQ_CODE.incrementAndGet();
        Intent authIntent = new Intent(ctx, AutofillAuthActivity.class);
        authIntent.setAction("com.vaultpass.app.AUTOFILL_AUTH_" + mode + "_" + reqId);
        authIntent.setData(android.net.Uri.parse("vaultpass://autofill/" + mode + "/" + System.nanoTime() + "/" + reqId));
        authIntent.putExtra(AutofillAuthActivity.EXTRA_MODE, mode);
        authIntent.putExtra(AutofillAuthActivity.EXTRA_PACKAGE, pkg);
        authIntent.putExtra(AutofillAuthActivity.EXTRA_DOMAIN, domain);
        if (userId != null) authIntent.putExtra(AutofillAuthActivity.EXTRA_USER_ID, userId);
        if (passId != null) authIntent.putExtra(AutofillAuthActivity.EXTRA_PASS_ID, passId);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 31) {
            flags |= PendingIntent.FLAG_MUTABLE;
        }
        return PendingIntent.getActivity(ctx, reqId, authIntent, flags).getIntentSender();
    }

    private static String resolveFriendlyTitle(Context ctx, String pkg, String domain) {
        if (domain != null && !domain.isEmpty()) {
            return VaultEntry.normalizeHost(domain);
        }
        if (pkg != null && !pkg.isEmpty()) {
            try {
                PackageManager pm = ctx.getPackageManager();
                ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
                CharSequence lbl = pm.getApplicationLabel(info);
                if (lbl != null && lbl.length() > 0) return lbl.toString();
            } catch (Throwable ignored) {}
            return pkg;
        }
        return Lang.tr(ctx, "Saved Login", "सेव किया लॉगिन", "સેવ કરેલું લૉગિન");
    }
}
