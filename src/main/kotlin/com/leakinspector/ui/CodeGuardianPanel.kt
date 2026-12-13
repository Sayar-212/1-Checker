package com.leakinspector.ui

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.leakinspector.analysis.AnalysisResult
import com.leakinspector.analysis.Analyzer
import com.leakinspector.model.Category
import com.leakinspector.model.Issue
import com.leakinspector.model.Severity
import java.awt.*
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.*
import javax.swing.border.EmptyBorder

class CodeGuardianPanel(private val project: Project) : JPanel(BorderLayout()) {

    private val runButton = JButton("▶  Run Analysis")
    private val statusLabel = JBLabel("Stage some files and press Run Analysis.")
    private val summaryLabel = JBLabel("")
    private val resultsPanel = JPanel()
    private val configWarningLabel = JBLabel("")

    init {
        background = JBColor.PanelBackground
        setupTopBar()
        setupResultsArea()
        setupBottomBar()
    }

    // ── Top bar ───────────────────────────────────────────────────────────────
    private fun setupTopBar() {
        val top = JPanel(BorderLayout(10, 0))
        top.background = JBColor.PanelBackground
        top.border = EmptyBorder(10, 12, 8, 12)

        val titlePanel = JPanel(FlowLayout(FlowLayout.LEFT, 6, 0))
        titlePanel.isOpaque = false

        val iconLabel = JBLabel("")   // icon comes from plugin.xml registration
        iconLabel.font = iconLabel.font.deriveFont(16f)

        val titleLabel = JBLabel("1°")
        titleLabel.font = titleLabel.font.deriveFont(Font.BOLD, 14f)

        val subtitleLabel = JBLabel("  Staged Files Analyser")
        subtitleLabel.font = subtitleLabel.font.deriveFont(Font.PLAIN, 11f)
        subtitleLabel.foreground = JBColor.GRAY

        titlePanel.add(iconLabel)
        titlePanel.add(titleLabel)
        titlePanel.add(subtitleLabel)

        runButton.apply {
            font = font.deriveFont(Font.BOLD, 12f)
            background = JBColor(Color(67, 160, 71), Color(46, 125, 50))
            foreground = Color.WHITE
            isFocusPainted = false
            border = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(JBColor(Color(46, 125, 50), Color(27, 94, 32))),
                BorderFactory.createEmptyBorder(6, 18, 6, 18)
            )
            cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            addActionListener { runAnalysis() }
        }

        top.add(titlePanel, BorderLayout.WEST)
        top.add(runButton, BorderLayout.EAST)

        // Config warning
        configWarningLabel.foreground = JBColor(Color(230, 162, 60), Color(230, 162, 60))
        configWarningLabel.font = configWarningLabel.font.deriveFont(10f)
        configWarningLabel.border = EmptyBorder(0, 12, 4, 12)
        configWarningLabel.isVisible = false

        val topWrapper = JPanel(BorderLayout())
        topWrapper.isOpaque = false
        topWrapper.add(top, BorderLayout.NORTH)
        topWrapper.add(configWarningLabel, BorderLayout.SOUTH)

        add(topWrapper, BorderLayout.NORTH)
    }

    // ── Scrollable results area ───────────────────────────────────────────────
    private fun setupResultsArea() {
        resultsPanel.layout = BoxLayout(resultsPanel, BoxLayout.Y_AXIS)
        resultsPanel.background = JBColor.PanelBackground

        val scroll = JBScrollPane(resultsPanel)
        scroll.border = BorderFactory.createMatteBorder(1, 0, 1, 0, JBColor.border())
        scroll.verticalScrollBarPolicy = ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED
        add(scroll, BorderLayout.CENTER)
    }

    // ── Bottom status bar ─────────────────────────────────────────────────────
    private fun setupBottomBar() {
        val bottom = JPanel(BorderLayout())
        bottom.background = JBColor.PanelBackground
        bottom.border = EmptyBorder(4, 12, 6, 12)
        statusLabel.foreground = JBColor.GRAY
        statusLabel.font = statusLabel.font.deriveFont(11f)
        summaryLabel.foreground = JBColor.GRAY
        summaryLabel.font = summaryLabel.font.deriveFont(11f)
        bottom.add(statusLabel, BorderLayout.WEST)
        bottom.add(summaryLabel, BorderLayout.EAST)
        add(bottom, BorderLayout.SOUTH)
    }

    // ── Run analysis ──────────────────────────────────────────────────────────
    private fun runAnalysis() {
        runButton.isEnabled = false
        runButton.text = "⏳  Scanning..."
        statusLabel.text = "Analysing staged files..."
        summaryLabel.text = ""
        resultsPanel.removeAll()
        resultsPanel.revalidate()
        resultsPanel.repaint()

        ApplicationManager.getApplication().executeOnPooledThread {
            val result = try {
                Analyzer.run(project)
            } catch (ex: Exception) {
                SwingUtilities.invokeLater {
                    statusLabel.text = "Error: ${ex.message}"
                    resetButton()
                }
                return@executeOnPooledThread
            }

            SwingUtilities.invokeLater {
                renderResults(result)
                resetButton()
            }
        }
    }

    private fun renderResults(result: AnalysisResult) {
        resultsPanel.removeAll()

        // Config warning
        if (!result.configFound) {
            configWarningLabel.text = "  ⚠ No .codeguardian/config.json found — using default package conventions."
            configWarningLabel.isVisible = true
        } else {
            configWarningLabel.isVisible = false
        }

        if (result.filesScanned == 0) {
            resultsPanel.add(emptyState("No staged .kt or .java files found.", "Run: git add <file> first."))
            statusLabel.text = "Nothing staged."
            summaryLabel.text = ""
        } else if (result.issues.isEmpty()) {
            resultsPanel.add(emptyState(
                "✅  All clear! No issues found.",
                "Scanned ${result.filesScanned} staged file(s)."
            ))
            statusLabel.text = "Scanned ${result.filesScanned} file(s) — clean!"
            summaryLabel.text = ""
        } else {
            // Render each category as a collapsible group
            for ((category, issues) in result.byCategory) {
                resultsPanel.add(buildCategoryGroup(category, issues))
                resultsPanel.add(Box.createVerticalStrut(2))
            }
            statusLabel.text = "${result.filesScanned} file(s) scanned · Double-click to jump to line"
            summaryLabel.text = "🔴 ${result.errorCount}  🟡 ${result.warningCount}  🔵 ${result.infoCount}"
        }

        resultsPanel.revalidate()
        resultsPanel.repaint()
    }

    // ── Category group (collapsible) ──────────────────────────────────────────
    private fun buildCategoryGroup(category: Category, issues: List<Issue>): JPanel {
        val group = JPanel(BorderLayout())
        group.background = JBColor.PanelBackground
        group.border = BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, JBColor.border()),
            EmptyBorder(0, 0, 0, 0)
        )

        // Header row
        val header = JPanel(BorderLayout())
        header.background = JBColor(Color(240, 240, 240), Color(50, 50, 50))
        header.border = EmptyBorder(6, 12, 6, 12)
        header.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)

        val highestSeverity = issues.minByOrNull { it.severity.ordinal }?.severity ?: Severity.INFO

        val headerLabel = JBLabel(
            "${category.emoji}  ${category.displayName}  " +
            "(${issues.size} issue${if (issues.size != 1) "s" else ""})  " +
            highestSeverity.emoji
        )
        headerLabel.font = headerLabel.font.deriveFont(Font.BOLD, 12f)

        val collapseLabel = JBLabel("▼")
        collapseLabel.foreground = JBColor.GRAY

        header.add(headerLabel, BorderLayout.WEST)
        header.add(collapseLabel, BorderLayout.EAST)

        // Issues list
        val issuesPanel = JPanel()
        issuesPanel.layout = BoxLayout(issuesPanel, BoxLayout.Y_AXIS)
        issuesPanel.background = JBColor.PanelBackground

        issues.forEach { issue ->
            issuesPanel.add(buildIssueRow(issue))
        }

        // Toggle collapse on header click
        header.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                issuesPanel.isVisible = !issuesPanel.isVisible
                collapseLabel.text = if (issuesPanel.isVisible) "▼" else "▶"
                group.revalidate()
                group.repaint()
            }
        })

        group.add(header, BorderLayout.NORTH)
        group.add(issuesPanel, BorderLayout.CENTER)
        return group
    }

    // ── Individual issue row ──────────────────────────────────────────────────
    private fun buildIssueRow(issue: Issue): JPanel {
        val row = JPanel(BorderLayout(8, 0))
        row.border = EmptyBorder(7, 16, 7, 12)
        row.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        row.maximumSize = Dimension(Int.MAX_VALUE, 80)

        val severityBadge = JBLabel(issue.severity.emoji)
        severityBadge.font = severityBadge.font.deriveFont(14f)
        severityBadge.preferredSize = Dimension(24, 20)
        severityBadge.verticalAlignment = SwingConstants.TOP

        val content = JPanel(GridLayout(3, 1, 0, 2))
        content.isOpaque = false

        val titleLabel = JBLabel("${issue.rule.replace('_', ' ')}  ·  line ${issue.line}")
        titleLabel.font = titleLabel.font.deriveFont(Font.BOLD, 11f)

        val msgLabel = JBLabel(issue.message)
        msgLabel.font = msgLabel.font.deriveFont(Font.PLAIN, 11f)
        msgLabel.foreground = JBColor.GRAY

        val fixLabel = JBLabel("💡 ${issue.suggestion}")
        fixLabel.font = fixLabel.font.deriveFont(Font.PLAIN, 10f)
        fixLabel.foreground = JBColor(Color(56, 142, 60), Color(129, 199, 132))

        content.add(titleLabel)
        content.add(msgLabel)
        content.add(fixLabel)

        val fileLabel = JBLabel(issue.file.substringAfterLast('/'))
        fileLabel.font = fileLabel.font.deriveFont(10f)
        fileLabel.foreground = JBColor.GRAY
        fileLabel.verticalAlignment = SwingConstants.TOP

        row.add(severityBadge, BorderLayout.WEST)
        row.add(content, BorderLayout.CENTER)
        row.add(fileLabel, BorderLayout.EAST)

        // Hover highlight
        row.addMouseListener(object : MouseAdapter() {
            override fun mouseEntered(e: MouseEvent) {
                row.background = JBColor(Color(230, 240, 255), Color(50, 60, 80))
            }
            override fun mouseExited(e: MouseEvent) {
                row.background = JBColor.PanelBackground
            }
            override fun mouseClicked(e: MouseEvent) {
                if (e.clickCount == 2) navigateTo(issue)
            }
        })

        row.background = JBColor.PanelBackground
        return row
    }

    // ── Empty state panel ─────────────────────────────────────────────────────
    private fun emptyState(title: String, subtitle: String): JPanel {
        val panel = JPanel(GridBagLayout())
        panel.background = JBColor.PanelBackground
        val inner = JPanel()
        inner.layout = BoxLayout(inner, BoxLayout.Y_AXIS)
        inner.isOpaque = false

        val t = JBLabel(title)
        t.font = t.font.deriveFont(Font.BOLD, 13f)
        t.alignmentX = Component.CENTER_ALIGNMENT

        val s = JBLabel(subtitle)
        s.foreground = JBColor.GRAY
        s.font = s.font.deriveFont(11f)
        s.alignmentX = Component.CENTER_ALIGNMENT

        inner.add(t)
        inner.add(Box.createVerticalStrut(6))
        inner.add(s)
        panel.add(inner)
        return panel
    }

    // ── Jump to file + line ───────────────────────────────────────────────────
    private fun navigateTo(issue: Issue) {
        val vFile = LocalFileSystem.getInstance()
            .findFileByPath("${project.basePath}/${issue.file}") ?: return
        OpenFileDescriptor(project, vFile, issue.line - 1, 0).navigate(true)
    }

    private fun resetButton() {
        runButton.isEnabled = true
        runButton.text = "▶  Run Analysis"
    }
}
