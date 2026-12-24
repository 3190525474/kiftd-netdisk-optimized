package kohgylw.kiftd.ui.module;

import java.awt.*;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

import kohgylw.kiftd.server.util.ConfigureReader;

public class SiteSettingWindow {

	private static JDialog dialog;
	private static JTextField titleField, subtitleField, bgField, accentField, annField, footerField;
	private static JComboBox<String> modeBox;
	private static JTextField inviteField, authField, groupField, minLenField;

	public static void showWindow() {
		if (dialog == null) {
			build();
		} else {
			refresh();
		}
		dialog.setVisible(true);
	}

	private static void build() {
		dialog = new JDialog(ServerUIModule.window, "Site Settings", true);
		dialog.setSize(560, 620);
		dialog.setLocationRelativeTo(ServerUIModule.window);
		JPanel root = new JPanel(new BorderLayout(8, 8));
		root.setBorder(new EmptyBorder(12, 12, 12, 12));
		JPanel form = new JPanel(new GridLayout(11, 2, 6, 6));
		form.add(new JLabel("Site title:"));
		titleField = new JTextField();
		form.add(titleField);
		form.add(new JLabel("Subtitle:"));
		subtitleField = new JTextField();
		form.add(subtitleField);
		form.add(new JLabel("Background image URL:"));
		bgField = new JTextField();
		form.add(bgField);
		form.add(new JLabel("Accent color (#RRGGBB):"));
		accentField = new JTextField();
		form.add(accentField);
		form.add(new JLabel("Announcement:"));
		annField = new JTextField();
		form.add(annField);
		form.add(new JLabel("Footer text:"));
		footerField = new JTextField();
		form.add(footerField);
		form.add(new JLabel("Signup mode:"));
		modeBox = new JComboBox<>(new String[] { "CLOSE", "OPEN", "REVIEW", "INVITE" });
		form.add(modeBox);
		form.add(new JLabel("Invite code:"));
		inviteField = new JTextField();
		form.add(inviteField);
		form.add(new JLabel("New user auth (cudrml):"));
		authField = new JTextField();
		form.add(authField);
		form.add(new JLabel("New user group:"));
		groupField = new JTextField();
		form.add(groupField);
		form.add(new JLabel("Min password length:"));
		minLenField = new JTextField();
		form.add(minLenField);
		root.add(form, BorderLayout.CENTER);
		JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
		JButton cancel = new JButton("Cancel");
		JButton apply = new JButton("Apply");
		cancel.addActionListener(e -> dialog.setVisible(false));
		apply.addActionListener(e -> apply());
		btns.add(cancel);
		btns.add(apply);
		root.add(btns, BorderLayout.SOUTH);
		dialog.setContentPane(root);
		refresh();
	}
	private static void refresh() {
		ConfigureReader cr = ConfigureReader.instance();
		titleField.setText(cr.getSiteTitle());
		subtitleField.setText(cr.getSiteSubtitle());
		bgField.setText(cr.getSiteBackground());
		accentField.setText(cr.getSiteAccent());
		annField.setText(cr.getSiteAnnouncement());
		footerField.setText(cr.getSiteFooter());
		String m = cr.getSignupMode();
		modeBox.setSelectedItem("OPEN".equals(m) ? "OPEN" : ("REVIEW".equals(m) ? "REVIEW" : ("INVITE".equals(m) ? "INVITE" : "CLOSE")));
		inviteField.setText(cr.getSignupInviteCode());
		authField.setText(cr.getSignupAuth());
		groupField.setText(cr.getSignupGroup());
		minLenField.setText(String.valueOf(cr.getPasswordMinLength()));
	}

	private static void apply() {
		Map<String, String> values = new LinkedHashMap<>();
		values.put("site.title", titleField.getText());
		values.put("site.subtitle", subtitleField.getText());
		values.put("site.background", bgField.getText());
		values.put("site.accent", accentField.getText());
		values.put("site.announcement", annField.getText());
		values.put("site.footer", footerField.getText());
		values.put("signup.mode", String.valueOf(modeBox.getSelectedItem()));
		values.put("signup.invite", inviteField.getText());
		values.put("signup.auth", authField.getText());
		values.put("signup.group", groupField.getText());
		values.put("password.minLength", minLenField.getText());
		boolean ok = ConfigureReader.instance().updateSiteConfig(values);
		if (ok) {
			JOptionPane.showMessageDialog(dialog, "Saved. Refresh the web page to apply.", "Site Settings",
					JOptionPane.INFORMATION_MESSAGE);
			dialog.setVisible(false);
		} else {
			JOptionPane.showMessageDialog(dialog, "Save failed. Check accent color / password length.", "Site Settings",
					JOptionPane.ERROR_MESSAGE);
		}
	}
}
