package uk.co.alt236.tabclirun.ui;


import dev.alt236.tabclirun.libs.config.Command;
import dev.alt236.tabclirun.libs.exec.result.CommandOutput;
import uk.co.alt236.tabclirun.resources.Resources;
import uk.co.alt236.tabclirun.ui.views.TabHost;

import javax.swing.*;
import java.awt.*;

class View {
    private final JFrame frame;
    private final TabHost tabHost;

    View(Resources resources, boolean verbose) {
        setupApplicationLookAndFeel();
        JFrame.setDefaultLookAndFeelDecorated(true);

        frame = new JFrame();
        tabHost = new TabHost(verbose);
        setupToolbar(resources);
    }

    void display() {
        final ScreenResolution screenResolution = new ScreenResolution();
        this.frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.setMinimumSize(new Dimension(500, 500));
        frame.setPreferredSize(new Dimension(screenResolution.getScreenResolution().width / 3,
                screenResolution.getScreenResolution().height / 3));
        frame.setContentPane(tabHost);
        frame.pack();

        tabHost.display();
        frame.setVisible(true);
    }


    void addTab(final Command command) {
        tabHost.addTab(command);
    }

    void setTabData(String commandName, CommandOutput commandOutput) {
        SwingUtilities.invokeLater(() -> {
            final int tabIndex = tabHost.findTabWithName(commandName);
            if (tabIndex < 0) {
                throw new IllegalStateException("Did not find a tab named '" + commandName + "'");
            }
            tabHost.setTabData(tabIndex, commandOutput);
        });
    }

    private void setupApplicationLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ClassNotFoundException | InstantiationException | UnsupportedLookAndFeelException | IllegalAccessException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    private void setupToolbar(Resources resources) {
        frame.setIconImage(resources.getImage("terminal-icon.png"));
        frame.setTitle("TabCliRun");
    }
}
