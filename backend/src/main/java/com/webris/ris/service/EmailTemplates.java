package com.webris.ris.service;

import org.springframework.web.util.HtmlUtils;

import java.util.List;

/**
 * Plain, email-safe HTML in the LabNexa look: navy header bar, white card, steel-blue accents.
 * Inline styles and tables only, because email apps ignore most CSS.
 */
public final class EmailTemplates {

    private static final String INK = "#10212E";
    private static final String SLATE = "#4E606C";
    private static final String LINE = "#E6ECEF";
    private static final String STEEL = "#2C6E8F";
    private static final String NAVY = "#13293A";

    private EmailTemplates() {}

    public static String esc(Object v) {
        return v == null ? "" : HtmlUtils.htmlEscape(String.valueOf(v));
    }

    /** The whole email around a body. */
    public static String layout(String preheader, String heading, String bodyHtml) {
        return "<!DOCTYPE html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width'></head>"
                + "<body style='margin:0;padding:0;background:#F3F6F8;font-family:Arial,Helvetica,sans-serif;color:" + INK + "'>"
                + "<div style='display:none;max-height:0;overflow:hidden'>" + esc(preheader) + "</div>"
                + "<table role='presentation' width='100%' cellpadding='0' cellspacing='0' style='background:#F3F6F8;padding:24px 12px'><tr><td align='center'>"
                + "<table role='presentation' width='100%' cellpadding='0' cellspacing='0' style='max-width:600px;background:#ffffff;border:1px solid " + LINE + ";border-radius:12px;overflow:hidden'>"
                + "<tr><td style='background:" + NAVY + ";padding:18px 28px'>"
                + "<span style='font-size:18px;font-weight:bold;color:#ffffff;letter-spacing:-0.2px'>LabNexa RIS</span></td></tr>"
                + "<tr><td style='padding:28px'>"
                + "<h1 style='margin:0 0 16px;font-size:22px;line-height:1.3;color:" + INK + "'>" + esc(heading) + "</h1>"
                + bodyHtml
                + "</td></tr>"
                + "<tr><td style='padding:18px 28px;border-top:1px solid " + LINE + ";font-size:12px;line-height:1.6;color:" + SLATE + "'>"
                + "LabNexa &middot; <a href='mailto:hello@labnexa.in' style='color:" + STEEL + "'>hello@labnexa.in</a> &middot; "
                + "<a href='https://labnexa.in' style='color:" + STEEL + "'>labnexa.in</a><br>"
                + "You get this email because your centre uses LabNexa RIS."
                + "</td></tr></table></td></tr></table></body></html>";
    }

    public static String p(String html) {
        return "<p style='margin:0 0 14px;font-size:15px;line-height:1.6;color:" + INK + "'>" + html + "</p>";
    }

    public static String small(String html) {
        return "<p style='margin:0 0 12px;font-size:13px;line-height:1.6;color:" + SLATE + "'>" + html + "</p>";
    }

    public static String h2(String text) {
        return "<h2 style='margin:24px 0 10px;font-size:16px;color:" + INK + "'>" + esc(text) + "</h2>";
    }

    public static String button(String label, String url) {
        return "<table role='presentation' cellpadding='0' cellspacing='0' style='margin:8px 0 18px'><tr>"
                + "<td style='background:" + INK + ";border-radius:8px'>"
                + "<a href='" + esc(url) + "' style='display:inline-block;padding:12px 22px;font-size:15px;font-weight:bold;color:#ffffff;text-decoration:none'>"
                + esc(label) + "</a></td></tr></table>";
    }

    /** Two-column list of label / value rows. Values are escaped. */
    public static String facts(List<String[]> rows) {
        StringBuilder b = new StringBuilder("<table role='presentation' width='100%' cellpadding='0' cellspacing='0' style='border:1px solid "
                + LINE + ";border-radius:8px;border-collapse:separate;margin:0 0 16px'>");
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            String border = i < rows.size() - 1 ? "border-bottom:1px solid " + LINE + ";" : "";
            b.append("<tr><td style='").append(border).append("padding:10px 14px;font-size:14px;color:").append(SLATE)
                    .append(";width:42%'>").append(esc(r[0])).append("</td>")
                    .append("<td style='").append(border).append("padding:10px 14px;font-size:14px;font-weight:bold;color:")
                    .append(INK).append("'>").append(esc(r[1])).append("</td></tr>");
        }
        return b.append("</table>").toString();
    }

    /** Rough plain-text version for email apps that do not show HTML. */
    public static String plainText(String html) {
        return HtmlUtils.htmlUnescape(html
                .replaceAll("(?is)<div style='display:none.*?</div>", "")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(p|h1|h2|tr)>", "\n")
                .replaceAll("(?i)</td>", "  ")
                .replaceAll("<[^>]+>", "")
                .replaceAll("[ \\t]+", " ")
                .replaceAll("\\n\\s*\\n\\s*\\n+", "\n\n")).trim();
    }
}
