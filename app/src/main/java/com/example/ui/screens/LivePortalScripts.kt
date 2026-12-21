package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.example.data.live.LivePortal
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

internal const val PORTAL_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

internal fun matchesPortal(sourcePortal: String, selected: LivePortal): Boolean {
    val src = sourcePortal.lowercase(Locale.US)
    return when (selected) {
        LivePortal.GEM -> src.contains("gem")
        LivePortal.CPPP -> src.contains("cppp")
        LivePortal.RAJ_EPROC -> src.contains("eproc rajasthan") || (src.contains("rajasthan") && !src.contains("sppp"))
        LivePortal.RAJ_SPPP -> src.contains("sppp")
        LivePortal.CENTRAL_ETENDERS -> src.contains("central eproc") || src.contains("etender")
    }
}

internal fun formatIndianLive(count: Int): String =
    NumberFormat.getIntegerInstance(Locale("en", "IN")).format(count.coerceAtLeast(0))

internal fun formatCompactLive(count: Int): String = when {
    count >= 100_000 -> String.format(Locale.US, "%.1fL", count / 100_000.0)
    count >= 10_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> formatIndianLive(count)
}

internal fun copyTextToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("city_filter", text))
}

internal fun buildAutoFillFilterScript(
    portal: LivePortal,
    query: String,
    autoSubmit: Boolean
): String {
    val quotedQuery = JSONObject.quote(query)
    val submitFlag = if (autoSubmit) "true" else "false"
    val selectors = when (portal) {
        LivePortal.GEM -> "['#searchBid', 'input[name=\"searchBid\"]', 'input[placeholder*=\"Search\"]']"
        LivePortal.CPPP, LivePortal.RAJ_EPROC, LivePortal.CENTRAL_ETENDERS ->
            "['#Keyword', '#txtKeyword', '#TenderId', 'input[name*=\"keyword\" i]', 'input[name*=\"tender\" i]', 'input[placeholder*=\"keyword\" i]', 'input[placeholder*=\"search\" i]', 'input[type=\"search\"]']"
        LivePortal.RAJ_SPPP ->
            "['input[name*=\"title\" i]', 'input[name*=\"search\" i]', 'input[name*=\"bid\" i]', 'input[placeholder*=\"search\" i]', 'input[type=\"search\" ]', 'input[type=\"text\"]']"
    }
    return """
        (function() {
          try {
            var q = $quotedQuery;
            var shouldSubmit = $submitFlag;
            var sels = $selectors;
            var target = null;
            for (var i = 0; i < sels.length; i++) {
              var els = document.querySelectorAll(sels[i]);
              for (var j = 0; j < els.length; j++) {
                var el = els[j];
                if (el && el.offsetParent !== null && !el.disabled && !el.readOnly && (el.type === 'text' || el.type === 'search' || !el.type)) {
                  target = el;
                  break;
                }
              }
              if (target) break;
            }
            if (!target) return 'not_found';
            target.focus();
            target.value = q;
            target.style.border = '2px solid #059669';
            target.dispatchEvent(new Event('input', { bubbles: true }));
            target.dispatchEvent(new Event('change', { bubbles: true }));
            target.scrollIntoView({ behavior: 'smooth', block: 'center' });
            if (shouldSubmit) {
              var btn = document.querySelector('#searchBidRA, .search_btn, button[type="submit"], input[type="submit"]');
              if (btn) {
                setTimeout(function(){ btn.click(); }, 180);
                return 'submitted';
              }
            }
            return 'filled';
          } catch (e) {
            return 'error';
          }
        })();
    """.trimIndent()
}

/**
 * Read-only DOM extractor executed via evaluateJavascript (no addJavascriptInterface).
 * Scans real rendered tender tables (NIC GePNIC list_table/activeTenders, SPPP bid lists)
 * and reports { status: "ok", items: [...] } or { status: "captcha" | "empty", items: [] }.
 */
internal val EXTRACT_PORTAL_TENDERS_SCRIPT = """
    (function() {
      try {
        var dateRe = /(\d{1,2}[-\/ ](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[-\/ ]\d{2,4}|\d{1,2}[-\/]\d{1,2}[-\/]\d{4}|\d{4}-\d{2}-\d{2})/i;
        var refRe = /[A-Z0-9]{2,}[\/_-][A-Z0-9\/_-]{3,}/;
        var badRe = /(re-login|session expired|access denied|request rejected|click here to|enable javascript)/i;
        var rows = document.querySelectorAll('tr');
        var out = [];
        var seen = {};
        for (var i = 0; i < rows.length; i++) {
          var tr = rows[i];
          if (tr.querySelector('table')) continue;
          var tds = tr.querySelectorAll('td');
          if (tds.length < 3) continue;
          var texts = [];
          for (var j = 0; j < tds.length; j++) {
            var t = (tds[j].innerText || tds[j].textContent || '').replace(/\s+/g, ' ').trim();
            if (t) texts.push(t);
          }
          if (texts.length < 3) continue;
          var dates = [];
          for (var d = 0; d < texts.length; d++) {
            var m = texts[d].match(dateRe);
            if (m) dates.push(m[1]);
          }
          if (dates.length === 0) continue;
          var bestDate = dates[dates.length - 1];
          var title = '';
          for (var k = 0; k < texts.length; k++) {
            var s = texts[k];
            if (!dateRe.test(s) && s.length >= 12 && s.length > title.length) {
              title = s;
            }
          }
          if (!title || badRe.test(title)) continue;
          title = title.replace(/^\d{1,3}\.\s*/, '').trim();
          var refId = '';
          for (var r = 0; r < texts.length; r++) {
            var rs = texts[r];
            if (rs !== title && refRe.test(rs) && rs.length <= 64) {
              refId = rs;
              break;
            }
          }
          var dept = '';
          for (var p = texts.length - 1; p >= 0; p--) {
            var ds = texts[p];
            if (ds !== title && ds !== refId && !dateRe.test(ds) && ds.length >= 5 && !/^\d{1,4}\.?$/.test(ds) && !/^[A-Z0-9\/_-]{6,}$/.test(ds)) {
              dept = ds;
              break;
            }
          }
          var a = tr.querySelector('a[href]');
          var href = a ? (a.getAttribute('href') || '') : '';
          var estValue = '';
          var emd = '';
          var amtRe = /(?:₹|rs\.?|inr)\s*[0-9][0-9,]*(?:\.[0-9]+)?(?:\s*(?:cr|crore|lakh|lac)s?)?|[0-9][0-9,]*(?:\.[0-9]+)?\s*(?:cr|crore|lakh|lac)s?/i;
          for (var mIdx = 0; mIdx < texts.length; mIdx++) {
            var am = texts[mIdx].match(amtRe);
            if (am) {
              if (!estValue) estValue = am[0];
              else if (!emd) emd = am[0];
            }
          }
          var key = (refId || title.slice(0, 60)) + '|' + bestDate;
          if (seen[key]) continue;
          seen[key] = true;
          out.push({
            title: title.slice(0, 260),
            dept: dept.slice(0, 180),
            date: bestDate,
            refId: refId,
            href: href,
            estValue: estValue,
            emd: emd
          });
          if (out.length >= 120) break;
        }
        var bodyTxt = ((document.body && document.body.innerText) || '').toLowerCase();
        var hasCaptcha = !!(document.querySelector('img[src*="captcha" i], input[name*="captcha" i]') || bodyTxt.indexOf('enter captcha') !== -1);
        var status = out.length > 0 ? 'ok' : (hasCaptcha ? 'captcha' : 'empty');
        return JSON.stringify({ status: status, items: out });
      } catch (e) {
        return JSON.stringify({ status: 'error', items: [] });
      }
    })();
""".trimIndent()

internal val DETECT_SESSION_EXPIRED_SCRIPT = """
    (function() {
      try {
        var txt = ((document.body && document.body.innerText) || '').toLowerCase();
        var expired = txt.indexOf('session in the client area has expired') !== -1 ||
                      txt.indexOf('session has expired') !== -1 ||
                      txt.indexOf('click here to re-login') !== -1;
        if (!expired) return 'ok';
        var links = Array.prototype.slice.call(document.querySelectorAll('a'));
        for (var i = 0; i < links.length; i++) {
          var ltxt = (links[i].innerText || links[i].textContent || '').toLowerCase();
          if (ltxt.indexOf('re-login') !== -1 || ltxt.indexOf('home') !== -1) {
            links[i].click();
            return 'recovered';
          }
        }
        return 'expired';
      } catch (e) {
        return 'ok';
      }
    })();
""".trimIndent()

internal val SKIP_LOGIN_TO_ACTIVE_TENDERS_SCRIPT = """
    (function() {
      try {
        var links = Array.prototype.slice.call(document.querySelectorAll('a'));
        var wanted = ['latest active tenders', 'active tenders', 'search active tenders', 'tenders by location', 'latest tenders', 'search for bid'];
        for (var w = 0; w < wanted.length; w++) {
          for (var i = 0; i < links.length; i++) {
            var txt = (links[i].innerText || links[i].textContent || '').trim().toLowerCase();
            if (txt.indexOf(wanted[w]) !== -1) {
              links[i].click();
              return 'clicked';
            }
          }
        }
        return 'not_found';
      } catch (e) {
        return 'error';
      }
    })();
""".trimIndent()

internal val MOBILE_VIEWPORT_SCRIPT = """
    (function() {
      try {
        var meta = document.querySelector('meta[name="viewport"]');
        if (!meta) {
          meta = document.createElement('meta');
          meta.name = 'viewport';
          document.head && document.head.appendChild(meta);
        }
        if (meta) {
          meta.content = 'width=device-width, initial-scale=1.0, maximum-scale=3.0, user-scalable=yes';
        }
        if (!document.getElementById('ith-mobile-style') && document.head) {
          var style = document.createElement('style');
          style.id = 'ith-mobile-style';
          style.textContent = 'html, body { max-width: 100vw !important; overflow-x: auto !important; -webkit-text-size-adjust: 105%; } table { max-width: 100% !important; display: block !important; overflow-x: auto !important; } img { max-width: 100% !important; height: auto !important; }';
          document.head.appendChild(style);
        }
      } catch (e) {}
    })();
""".trimIndent()
