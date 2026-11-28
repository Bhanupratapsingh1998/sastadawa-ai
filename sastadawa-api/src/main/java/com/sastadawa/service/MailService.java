package com.sastadawa.service;

import com.sastadawa.model.ComparisonItem;
import com.sastadawa.model.ScanResult;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

/** Emails the PDF report through Gmail SMTP. A mail failure never fails the scan. */
@Service
public class MailService {
    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private static final String LOGO_CID = "sastadawa-logo";

    private final JavaMailSender mailSender;
    private final String from;

    public MailService(JavaMailSender mailSender, @Value("${spring.mail.username:}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    public boolean isConfigured() {
        return from != null && !from.isBlank();
    }

    /** @return "sent", "failed" or "not_configured" */
    public String sendReport(String to, ScanResult r, byte[] pdf) {
        if (!isConfigured()) {
            log.info("Mail not configured (GMAIL_USER / GMAIL_APP_PASSWORD), skipping email for {}", r.scanId());
            return "not_configured";
        }
        try {
            MimeMessage msg = mailSender.createMimeMessage();
            var helper = new MimeMessageHelper(msg, true, "UTF-8");
            helper.setFrom(from, "SastaDawa AI");
            helper.setTo(to);
            helper.setSubject("Your SastaDawa AI savings report · save ₹" + ScanService.money(r.totalSaving())
                    + " (" + r.savingPercent() + "%)");
            helper.setText(plainText(r), html(r));
            helper.addInline(LOGO_CID, new ByteArrayResource(LogoImage.png()), "image/png");
            helper.addAttachment("sastadawa-report-" + r.scanId() + ".pdf", new ByteArrayResource(pdf), "application/pdf");
            mailSender.send(msg);
            return "sent";
        } catch (Exception e) {
            log.warn("Mail failed, scan still completes: {}", e.getMessage());
            return "failed";
        }
    }

    private static String plainText(ScanResult r) {
        return "Hi,\n\nYour medicine savings report (" + r.scanId() + ") is attached.\n"
                + "Branded total: Rs. " + ScanService.money(r.brandTotal())
                + "\nJan Aushadhi generic total: Rs. " + ScanService.money(r.genericTotal())
                + "\nYou save: Rs. " + ScanService.money(r.totalSaving()) + " (" + r.savingPercent() + "%)\n\n"
                + "Generics have the same salt and strength. Confirm with your doctor or pharmacist before switching.\n\n"
                + "- SastaDawa AI";
    }

    private static String html(ScanResult r) {
        var rows = new StringBuilder();
        for (ComparisonItem i : r.items()) {
            rows.append("<tr><td style='padding:6px 8px;border-bottom:1px solid #e2e8f0'><b>")
                    .append(esc(i.prescribed())).append("</b></td><td style='padding:6px 8px;border-bottom:1px solid #e2e8f0'>")
                    .append(i.matched() ? esc(i.generic()) : "<i>No generic found</i>")
                    .append("</td><td style='padding:6px 8px;border-bottom:1px solid #e2e8f0;text-align:right;color:#b91c1c'>")
                    .append(i.isCompared() ? "₹" + ScanService.money(i.brandCost()) : "–")
                    .append("</td><td style='padding:6px 8px;border-bottom:1px solid #e2e8f0;text-align:right;color:#047857'>")
                    .append(i.matched() ? "₹" + ScanService.money(i.genericCost()) : "–")
                    .append("</td></tr>");
        }
        return """
                <div style="font-family:Inter,Segoe UI,Arial,sans-serif;color:#0f172a;max-width:560px">
                  <table role="presentation" cellpadding="0" cellspacing="0" style="border-collapse:collapse;margin-bottom:14px">
                    <tr>
                      <td style="vertical-align:middle"><img src="cid:sastadawa-logo" width="44" height="44" alt="SastaDawa AI" style="display:block;border:0;border-radius:11px"></td>
                      <td style="vertical-align:middle;padding-left:12px">
                        <div style="font-size:19px;font-weight:800;line-height:1.2">SastaDawa AI
                          <span style="font-size:11px;font-weight:700;color:#6d28d9;background:#ede9fe;border:1px solid #ddd6fe;border-radius:999px;padding:2px 8px;vertical-align:middle">AI Agent</span>
                        </div>
                        <div style="font-size:13px;color:#64748b">Generic Medicine Saver</div>
                      </td>
                    </tr>
                  </table>
                  <div style="height:2px;background:#0f766e;margin-bottom:16px"></div>
                  <h2 style="margin:0 0 4px">Your medicine savings report</h2>
                  <p style="margin:0 0 16px;color:#475569">Report %s · %d of %d medicines matched to Jan Aushadhi generics</p>
                  <div style="background:#0f766e;color:#fff;border-radius:10px;padding:14px 16px;margin-bottom:16px">
                    <div style="font-size:13px">You save</div>
                    <div style="font-size:26px;font-weight:800">₹%s <span style="font-size:15px">(%d%%)</span></div>
                    <div style="font-size:13px;opacity:.85">₹%s branded → ₹%s generic</div>
                  </div>
                  <table style="border-collapse:collapse;width:100%%;font-size:14px">
                    <tr style="background:#f1f5f9"><th align="left" style="padding:6px 8px">Prescribed</th><th align="left" style="padding:6px 8px">Generic</th><th align="right" style="padding:6px 8px">Branded</th><th align="right" style="padding:6px 8px">Generic</th></tr>
                    %s
                  </table>
                  <p style="margin-top:16px;padding:10px 12px;background:#fefce8;border:1px solid #fde68a;border-radius:8px;font-size:13px;color:#854d0e">
                    Generics have the same salt and strength. Confirm with your doctor or pharmacist before switching.
                  </p>
                  <p style="color:#64748b;font-size:12px">The full report is attached as a PDF. · SastaDawa AI</p>
                </div>
                """.formatted(esc(r.scanId()), r.matchedCount(), r.items().size(),
                ScanService.money(r.totalSaving()), r.savingPercent(),
                ScanService.money(r.brandTotal()), ScanService.money(r.genericTotal()), rows);
    }

    private static String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }
}
