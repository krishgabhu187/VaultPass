package com.vaultpass.app;

import android.app.assist.AssistStructure;
import android.content.ComponentName;
import android.text.InputType;
import android.util.Pair;
import android.view.View;
import android.view.ViewStructure;
import android.view.autofill.AutofillId;
import android.view.autofill.AutofillValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Traverses Android AssistStructure to locate login username/email/password fields and web domain. */
public final class AutofillParser {
    public String packageName = "";
    public String webDomain = "";
    public AutofillId usernameId = null;
    public AutofillId passwordId = null;
    public String usernameValue = "";
    public String passwordValue = "";
    private boolean usernameVisible = false;
    private boolean passwordVisible = false;
    private AutofillId weakUserCandidateId = null;
    private String weakUserCandidateVal = "";
    private boolean weakUserCandidateVisible = false;
    public final List<AutofillId> focusedIds = new ArrayList<>();
    public final List<AutofillId> allIds = new ArrayList<>();

    private static final java.util.regex.Pattern OTP_WORD =
            java.util.regex.Pattern.compile("\\b(otp|totp|2fa|mfa|verification|one[-_ ]?time)\\b");
    private String currentDomain = "";

    private AutofillParser() {}

    public boolean hasLoginFields() {
        return usernameId != null || passwordId != null;
    }

    public static AutofillParser parse(AssistStructure structure) {
        AutofillParser p = new AutofillParser();
        if (structure == null) return p;
        ComponentName comp = structure.getActivityComponent();
        if (comp != null && comp.getPackageName() != null) {
            p.packageName = comp.getPackageName();
        }
        int windows = structure.getWindowNodeCount();
        for (int i = 0; i < windows; i++) {
            AssistStructure.WindowNode wn = structure.getWindowNodeAt(i);
            if (wn != null && wn.getRootViewNode() != null) {
                p.traverse(wn.getRootViewNode(), "");
            }
        }
        // Promote generic phone/account field ONLY when paired with a real password field in the form
        if (p.usernameId == null && p.passwordId != null && p.weakUserCandidateId != null) {
            p.recordUsername(p.weakUserCandidateId, p.weakUserCandidateVal, p.weakUserCandidateVisible);
        }
        return p;
    }

    private void traverse(AssistStructure.ViewNode node, String inheritedDomain) {
        if (node == null) return;

        String scopeDomain = inheritedDomain;
        // Trust web domain strictly from allowlisted browser packages (prevents spoofed domain theft)
        if (VaultEntry.isBrowserPackage(packageName)) {
            String wd = node.getWebDomain();
            if (wd != null && !wd.trim().isEmpty()) {
                scopeDomain = VaultEntry.normalizeHost(wd);
            }
        }

        AutofillId id = node.getAutofillId();
        boolean isField = isEditableOrAutofillable(node);

        if (id != null && isField) {
            allIds.add(id);
            if (node.isFocused()) {
                focusedIds.add(id);
            }
            currentDomain = scopeDomain;
            classify(node, id);
        }

        int childCount = node.getChildCount();
        for (int i = 0; i < childCount; i++) {
            traverse(node.getChildAt(i), scopeDomain);
        }
    }

    private boolean isEditableOrAutofillable(AssistStructure.ViewNode node) {
        if (node.getAutofillType() == View.AUTOFILL_TYPE_TEXT) return true;
        String cls = node.getClassName();
        if (cls != null && (cls.contains("EditText") || cls.contains("AutoCompleteTextView"))) {
            return true;
        }
        ViewStructure.HtmlInfo html = node.getHtmlInfo();
        if (html != null && "input".equalsIgnoreCase(html.getTag())) {
            String type = htmlAttr(html, "type");
            if (type == null || type.isEmpty() || "text".equals(type) || "email".equals(type)
                    || "password".equals(type) || "tel".equals(type) || "number".equals(type)
                    || "search".equals(type)) {
                return true;
            }
        }
        return false;
    }

    private void recordPassword(AutofillId id, String textVal, boolean visible) {
        if (passwordId == null
                || (!passwordVisible && visible)
                || (passwordVisible == visible && passwordValue.isEmpty() && !textVal.isEmpty())) {
            passwordId = id;
            passwordVisible = visible;
            passwordValue = textVal;
            if (!currentDomain.isEmpty() && (visible || webDomain.isEmpty())) {
                webDomain = currentDomain;
            }
        }
    }

    private void recordUsername(AutofillId id, String textVal, boolean visible) {
        if (usernameId == null
                || (!usernameVisible && visible)
                || (usernameVisible == visible && usernameValue.isEmpty() && !textVal.isEmpty())) {
            usernameId = id;
            usernameVisible = visible;
            usernameValue = textVal;
            if (passwordId == null && !currentDomain.isEmpty() && (visible || webDomain.isEmpty())) {
                webDomain = currentDomain;
            }
        }
    }

    private void classify(AssistStructure.ViewNode node, AutofillId id) {
        String textVal = extractText(node);
        boolean visible = node.getVisibility() == View.VISIBLE;
        String[] hints = node.getAutofillHints();

        // 1. Check explicit autofill hints first (highest precision)
        if (hints != null) {
            for (String h : hints) {
                if (h == null) continue;
                String hl = h.toLowerCase(Locale.ROOT);
                if (hl.contains("password")) {
                    recordPassword(id, textVal, visible);
                    return;
                }
                if (hl.contains("username") || hl.contains("email")) {
                    recordUsername(id, textVal, visible);
                    return;
                }
            }
        }

        // 2. Check HTML <input> attributes for web forms
        ViewStructure.HtmlInfo html = node.getHtmlInfo();
        if (html != null && "input".equalsIgnoreCase(html.getTag())) {
            String type = htmlAttr(html, "type");
            String ac = htmlAttr(html, "autocomplete");
            if (ac.contains("one-time-code") || ac.contains("cc-") || ac.contains("verification")) {
                return;
            }
            String name = htmlAttr(html, "name");
            String domId = htmlAttr(html, "id");
            String placeholder = htmlAttr(html, "placeholder");
            String ariaLabel = htmlAttr(html, "aria-label");
            String combined = (type + " " + ac + " " + name + " " + domId + " " + placeholder + " " + ariaLabel)
                    .toLowerCase(Locale.ROOT);
            if ("search".equals(type) && !combined.contains("password")) {
                return;
            }
            if ((combined.contains("search") || OTP_WORD.matcher(combined).find())
                    && !"password".equals(type) && !combined.contains("current-password")) {
                return;
            }

            if ("password".equals(type) || combined.contains("current-password")
                    || combined.contains("new-password") || combined.contains("passwd")
                    || combined.contains("password")) {
                recordPassword(id, textVal, visible);
                return;
            }
            if ("email".equals(type) || combined.contains("username") || combined.contains("email")
                    || combined.contains("identifier") || combined.contains("login")
                    || combined.contains("userid") || combined.contains("user_name")) {
                recordUsername(id, textVal, visible);
                return;
            }
            if (combined.contains("account") || combined.contains("phone") || combined.contains("mobile")) {
                if (passwordId != null) {
                    recordUsername(id, textVal, visible);
                } else if (weakUserCandidateId == null || (!weakUserCandidateVisible && visible)) {
                    weakUserCandidateId = id;
                    weakUserCandidateVal = textVal;
                    weakUserCandidateVisible = visible;
                }
                return;
            }
        }

        // 3. Check Android InputType
        int it = node.getInputType();
        int cls = it & InputType.TYPE_MASK_CLASS;
        int var = it & InputType.TYPE_MASK_VARIATION;
        if (cls == InputType.TYPE_CLASS_TEXT) {
            if (var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                    || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD) {
                recordPassword(id, textVal, visible);
                return;
            }
            if (var == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    || var == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) {
                recordUsername(id, textVal, visible);
                return;
            }
        } else if (cls == InputType.TYPE_CLASS_NUMBER && var == InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
            recordPassword(id, textVal, visible);
            return;
        }

        // 4. Fallback heuristics using hint / idEntry / contentDescription
        String meta = (safe(node.getHint()) + " " + safe(node.getIdEntry()) + " "
                + safe(node.getHintIdEntry()) + " " + safe(node.getContentDescription()))
                .toLowerCase(Locale.ROOT);

        // Ignore search bars and OTP/verification fields!
        if ((meta.contains("search") || OTP_WORD.matcher(meta).find() || meta.contains("cc-"))
                && !meta.contains("password") && !meta.contains("login")) {
            return;
        }

        if (meta.contains("password") || meta.contains("passcode") || meta.contains("passwd")) {
            recordPassword(id, textVal, visible);
        } else if (meta.contains("username") || meta.contains("email") || meta.contains("e-mail")
                || meta.contains("identifier") || meta.contains("user id") || meta.contains("login")) {
            recordUsername(id, textVal, visible);
        } else if (meta.contains("phone") || meta.contains("mobile")) {
            if (passwordId != null) {
                recordUsername(id, textVal, visible);
            } else if (weakUserCandidateId == null || (!weakUserCandidateVisible && visible)) {
                weakUserCandidateId = id;
                weakUserCandidateVal = textVal;
                weakUserCandidateVisible = visible;
            }
        }
    }

    private static String extractText(AssistStructure.ViewNode node) {
        AutofillValue val = node.getAutofillValue();
        if (val != null && val.isText() && val.getTextValue() != null) {
            return val.getTextValue().toString();
        }
        CharSequence t = node.getText();
        return t == null ? "" : t.toString();
    }

    private static String htmlAttr(ViewStructure.HtmlInfo info, String key) {
        List<Pair<String, String>> attrs = info.getAttributes();
        if (attrs == null) return "";
        for (Pair<String, String> pair : attrs) {
            if (pair != null && key.equalsIgnoreCase(pair.first) && pair.second != null) {
                return pair.second.trim().toLowerCase(Locale.ROOT);
            }
        }
        return "";
    }

    private static String safe(CharSequence cs) {
        return cs == null ? "" : cs.toString();
    }
}
