import QtQuick
import QtQuick.Controls
import QtQuick.Dialogs
import QtQuick.Layouts

ApplicationWindow {
    id: win
    visible: true
    width: 1120
    height: 760
    title: "TalentMatch AI — Cross-Platform QML Desktop"
    color: "#0c111b"

    property string backendUrl: "http://localhost:8080"
    property string statusText: "Demo Mode (connect Spring Boot on :8080 for live runs)"
    property string sessionId: "demo-session-2026"
    property string activeTab: "screening"
    property int corpusCount: 120
    property var selectedFileUrls: []
    property var resumeFeed: [
        { name: "John Patel", info: "4.5 yrs · React, TypeScript, GraphQL, Docker" },
        { name: "Jane Chen", info: "5.2 yrs · Next.js, GraphQL, AWS, TypeScript" },
        { name: "Sarah Khan", info: "3.1 yrs · React, CSS, Accessibility" },
        { name: "Marcus Lee", info: "2.9 yrs · React, HTML, CSS" }
    ]
    property var candidates: [
        { id: "john-patel", name: "John Patel", decision: "HIRE", score: "0.892", mustHave: "100%", exp: "4.5 yrs", quote: "Architected React 18 and strict TypeScript analytics portal serving 180k MAU." },
        { id: "jane-chen", name: "Jane Chen", decision: "HIRE", score: "0.850", mustHave: "75%", exp: "5.2 yrs", quote: "Built Next.js + GraphQL storefront deployed on AWS ECS reducing LCP to 1.6s." },
        { id: "sarah-khan", name: "Sarah Khan", decision: "BORDERLINE", score: "0.683", mustHave: "75%", exp: "3.1 yrs", quote: "Developed accessible React design system adopted by 6 product squads." },
        { id: "marcus-lee", name: "Marcus Lee", decision: "NO_HIRE", score: "0.495", mustHave: "50%", exp: "2.9 yrs", quote: "Built marketing landing pages and interactive React widgets for 2.9 years." }
    ]

    function fileNameFromUrl(urlStr) {
        var idx = urlStr.lastIndexOf("/")
        return idx >= 0 ? decodeURIComponent(urlStr.substring(idx + 1)) : urlStr
    }

    function runScreening(jdText) {
        statusText = "Calling " + backendUrl + "/api/sessions..."
        var xhr = new XMLHttpRequest()
        xhr.open("POST", backendUrl + "/api/sessions")
        xhr.setRequestHeader("Content-Type", "application/json")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            if (xhr.status >= 200 && xhr.status < 300) {
                var data = JSON.parse(xhr.responseText)
                sessionId = data.sessionId || sessionId
                statusText = "Live Spring API connected · session " + sessionId
            } else {
                statusText = "Backend offline — showing deterministic Demo Mode shortlist"
            }
        }
        xhr.send(JSON.stringify({ jdText: jdText }))
    }

    function uploadSelectedResumes() {
        if (selectedFileUrls.length === 0) {
            statusText = "Pick at least one .pdf, .docx, .txt, or .md file first."
            return
        }
        statusText = "Uploading " + selectedFileUrls.length + " resume(s)..."
        resumeUploader.uploadFiles(backendUrl, selectedFileUrls)
    }

    function submitTextResume(name, content) {
        if (name.trim().length < 2 || content.trim().length < 20) {
            statusText = "Enter a candidate name and at least 20 characters of resume text."
            return
        }
        statusText = "Sending text resume to " + backendUrl + "/api/resumes/text..."
        var xhr = new XMLHttpRequest()
        xhr.open("POST", backendUrl + "/api/resumes/text")
        xhr.setRequestHeader("Content-Type", "application/json")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            if (xhr.status >= 200 && xhr.status < 300) {
                var report = JSON.parse(xhr.responseText)
                corpusCount += (report.ingestedCount || 0)
                statusText = "Live API: ingested " + report.ingestedCount + ", skipped " + report.skippedDuplicatesCount + ", failed " + report.failedCount
                var next = resumeFeed.slice(0)
                next.unshift({ name: name.trim(), info: "Ingested via Live API" })
                resumeFeed = next
            } else {
                corpusCount += 1
                var demoNext = resumeFeed.slice(0)
                demoNext.unshift({ name: name.trim(), info: "Added in Demo Mode (start backend :8080 for pgvector)" })
                resumeFeed = demoNext
                statusText = "Demo Mode: added \"" + name.trim() + "\" to local corpus (" + corpusCount + ")"
            }
            pasteNameField.text = ""
            pasteContentArea.text = ""
        }
        xhr.send(JSON.stringify({ name: name.trim(), content: content.trim() }))
    }

    Connections {
        target: resumeUploader
        function onUploadFinished(success, message) {
            if (success) {
                var report = JSON.parse(message)
                corpusCount += (report.ingestedCount || 0)
                statusText = "Live API: ingested " + report.ingestedCount + ", skipped " + report.skippedDuplicatesCount + ", failed " + report.failedCount
                var next = resumeFeed.slice(0)
                for (var i = 0; i < selectedFileUrls.length; i++) {
                    next.unshift({ name: fileNameFromUrl(selectedFileUrls[i]), info: "Uploaded to Spring Boot API" })
                }
                resumeFeed = next
            } else {
                var added = selectedFileUrls.length
                corpusCount += added
                var demoNext = resumeFeed.slice(0)
                for (var j = 0; j < selectedFileUrls.length; j++) {
                    demoNext.unshift({ name: fileNameFromUrl(selectedFileUrls[j]), info: "Queued in Demo Mode (backend offline)" })
                }
                resumeFeed = demoNext
                statusText = "Demo Mode: queued " + added + " file(s) locally (corpus " + corpusCount + ")"
            }
            selectedFileUrls = []
        }
    }

    FileDialog {
        id: resumeFileDialog
        title: "Select Resume Files"
        fileMode: FileDialog.OpenFiles
        nameFilters: ["Resumes (*.pdf *.docx *.txt *.md)", "All files (*)"]
        onAccepted: {
            var urls = []
            for (var i = 0; i < selectedFiles.length; i++) {
                urls.push(selectedFiles[i].toString())
            }
            win.selectedFileUrls = urls
            win.statusText = urls.length + " resume file(s) selected — click Upload & Index."
        }
    }

    header: ToolBar {
        background: Rectangle { color: "#131b2b"; border.color: "#28354d" }
        RowLayout {
            anchors.fill: parent
            anchors.leftMargin: 16
            anchors.rightMargin: 16
            spacing: 12

            Text {
                text: "TalentMatch AI"
                color: "#e8eef9"
                font.pixelSize: 18
                font.bold: true
            }
            Button {
                text: "Screening"
                highlighted: activeTab === "screening"
                onClicked: activeTab = "screening"
            }
            Button {
                text: "Add Resumes (" + win.corpusCount + ")"
                highlighted: activeTab === "resumes"
                onClicked: activeTab = "resumes"
            }
            Button {
                text: "Compare"
                highlighted: activeTab === "compare"
                onClicked: activeTab = "compare"
            }
            Button {
                text: "Traces & Evals"
                highlighted: activeTab === "traces"
                onClicked: activeTab = "traces"
            }
            Item { Layout.fillWidth: true }
            Text {
                text: statusText
                color: "#9fb0cc"
                font.pixelSize: 12
                elide: Text.ElideRight
            }
        }
    }

    ColumnLayout {
        anchors.fill: parent
        anchors.margins: 20
        spacing: 16

        // Tab 1: Screening Workspace
        ColumnLayout {
            visible: activeTab === "screening"
            Layout.fillWidth: true
            Layout.fillHeight: true
            spacing: 12

            Rectangle {
                Layout.fillWidth: true
                height: 128
                radius: 10
                color: "#131b2b"
                border.color: "#28354d"

                ColumnLayout {
                    anchors.fill: parent
                    anchors.margins: 14
                    spacing: 8
                    Text { text: "Job Description"; color: "#e8eef9"; font.bold: true; font.pixelSize: 14 }
                    RowLayout {
                        Layout.fillWidth: true
                        spacing: 10
                        TextField {
                            id: jdField
                            Layout.fillWidth: true
                            text: "Senior React Engineer with 3+ years of React and TypeScript experience. Nice to have: GraphQL, Next.js, AWS."
                            color: "#e8eef9"
                            background: Rectangle { color: "#0c111b"; radius: 6; border.color: "#28354d" }
                        }
                        Button {
                            text: "Run 3-Round Screening"
                            onClicked: win.runScreening(jdField.text)
                        }
                    }
                }
            }

            ListView {
                Layout.fillWidth: true
                Layout.fillHeight: true
                spacing: 10
                clip: true
                model: win.candidates
                delegate: Rectangle {
                    width: ListView.view.width
                    height: 98
                    radius: 10
                    color: "#131b2b"
                    border.color: "#28354d"

                    ColumnLayout {
                        anchors.fill: parent
                        anchors.margins: 14
                        spacing: 6
                        RowLayout {
                            Layout.fillWidth: true
                            Text {
                                text: "#" + (index + 1) + "  " + modelData.name
                                color: "#e8eef9"
                                font.bold: true
                                font.pixelSize: 16
                            }
                            Item { Layout.fillWidth: true }
                            Rectangle {
                                width: 100; height: 24; radius: 12
                                color: modelData.decision === "HIRE" ? "#103224" : (modelData.decision === "BORDERLINE" ? "#3b2a0d" : "#3c161d")
                                Text {
                                    anchors.centerIn: parent
                                    text: modelData.decision
                                    color: modelData.decision === "HIRE" ? "#6ee7b7" : (modelData.decision === "BORDERLINE" ? "#fcd34d" : "#fda4af")
                                    font.bold: true; font.pixelSize: 11
                                }
                            }
                        }
                        Text {
                            text: "Score: " + modelData.score + "   ·   Must-Have: " + modelData.mustHave + "   ·   Experience: " + modelData.exp
                            color: "#9fb0cc"; font.pixelSize: 13
                        }
                        Text {
                            text: "\"" + modelData.quote + "\""
                            color: "#c8d6ef"; font.pixelSize: 12; font.italic: true; elide: Text.ElideRight; Layout.fillWidth: true
                        }
                    }
                }
            }
        }

        // Tab 2: Add Resumes (FileDialog + Paste Text)
        ColumnLayout {
            visible: activeTab === "resumes"
            Layout.fillWidth: true
            Layout.fillHeight: true
            spacing: 12

            RowLayout {
                Layout.fillWidth: true
                spacing: 12

                Rectangle {
                    Layout.fillWidth: true
                    Layout.preferredHeight: 220
                    radius: 10
                    color: "#131b2b"
                    border.color: "#28354d"

                    ColumnLayout {
                        anchors.fill: parent
                        anchors.margins: 16
                        spacing: 10

                        Text { text: "Upload Resume Files (.pdf, .docx, .txt, .md)"; color: "#e8eef9"; font.bold: true; font.pixelSize: 15 }
                        Text {
                            text: win.selectedFileUrls.length === 0
                                  ? "No files selected. Files are validated with PathSandboxGuard and SHA-256 deduplicated."
                                  : win.selectedFileUrls.length + " file(s) ready: " + win.selectedFileUrls.map(win.fileNameFromUrl).join(", ")
                            color: "#9fb0cc"
                            font.pixelSize: 12
                            wrapMode: Text.WordWrap
                            Layout.fillWidth: true
                        }
                        Item { Layout.fillHeight: true }
                        RowLayout {
                            spacing: 10
                            Button {
                                text: "Browse Files..."
                                onClicked: resumeFileDialog.open()
                            }
                            Button {
                                text: "Upload & Index"
                                highlighted: win.selectedFileUrls.length > 0
                                enabled: win.selectedFileUrls.length > 0
                                onClicked: win.uploadSelectedResumes()
                            }
                        }
                    }
                }

                Rectangle {
                    Layout.fillWidth: true
                    Layout.preferredHeight: 220
                    radius: 10
                    color: "#131b2b"
                    border.color: "#28354d"

                    ColumnLayout {
                        anchors.fill: parent
                        anchors.margins: 16
                        spacing: 8

                        Text { text: "Paste Resume Text"; color: "#e8eef9"; font.bold: true; font.pixelSize: 15 }
                        TextField {
                            id: pasteNameField
                            Layout.fillWidth: true
                            placeholderText: "Candidate or file name (e.g. Priya Sharma)"
                            color: "#e8eef9"
                            background: Rectangle { color: "#0c111b"; radius: 6; border.color: "#28354d" }
                        }
                        ScrollView {
                            Layout.fillWidth: true
                            Layout.fillHeight: true
                            TextArea {
                                id: pasteContentArea
                                placeholderText: "Paste skills, experience, and projects..."
                                color: "#e8eef9"
                                wrapMode: TextArea.Wrap
                                background: Rectangle { color: "#0c111b"; radius: 6; border.color: "#28354d" }
                            }
                        }
                        Button {
                            text: "Add Text Resume"
                            onClicked: win.submitTextResume(pasteNameField.text, pasteContentArea.text)
                        }
                    }
                }
            }

            Rectangle {
                Layout.fillWidth: true
                Layout.fillHeight: true
                radius: 10
                color: "#131b2b"
                border.color: "#28354d"

                ColumnLayout {
                    anchors.fill: parent
                    anchors.margins: 16
                    spacing: 8

                    Text {
                        text: "Indexed Resume Corpus (" + win.corpusCount + " total)"
                        color: "#e8eef9"
                        font.bold: true
                        font.pixelSize: 15
                    }
                    ListView {
                        Layout.fillWidth: true
                        Layout.fillHeight: true
                        clip: true
                        spacing: 6
                        model: win.resumeFeed
                        delegate: Rectangle {
                            width: ListView.view.width
                            height: 44
                            radius: 6
                            color: "#0c111b"
                            border.color: "#28354d"
                            RowLayout {
                                anchors.fill: parent
                                anchors.leftMargin: 12
                                anchors.rightMargin: 12
                                Text { text: modelData.name; color: "#e8eef9"; font.bold: true; font.pixelSize: 13 }
                                Item { Layout.fillWidth: true }
                                Text { text: modelData.info; color: "#9fb0cc"; font.pixelSize: 12 }
                            }
                        }
                    }
                }
            }
        }

        // Tab 3: Pairwise Compare
        Rectangle {
            visible: activeTab === "compare"
            Layout.fillWidth: true
            Layout.fillHeight: true
            radius: 10
            color: "#131b2b"
            border.color: "#28354d"

            ColumnLayout {
                anchors.fill: parent
                anchors.margins: 20
                spacing: 12
                Text { text: "Why did John Patel rank higher than Jane Chen?"; color: "#e8eef9"; font.pixelSize: 18; font.bold: true }
                Text { text: "John Patel (0.892) vs Jane Chen (0.850): Net +0.042\n- Must-have contribution: +0.150 (100% vs 75%, weight 0.60)\n- Nice-to-have contribution: -0.083 (67% vs 100%, weight 0.25)\n- Experience contribution: 0.000 (both exceed 3.0 yrs cutoff)"; color: "#c8d6ef"; font.pixelSize: 14 }
                Item { Layout.fillHeight: true }
            }
        }

        // Tab 4: Traces & Golden Evals
        Rectangle {
            visible: activeTab === "traces"
            Layout.fillWidth: true
            Layout.fillHeight: true
            radius: 10
            color: "#131b2b"
            border.color: "#28354d"

            ColumnLayout {
                anchors.fill: parent
                anchors.margins: 20
                spacing: 12
                Text { text: "Persistent Execution Traces & 26-Scenario Golden Eval Suite"; color: "#e8eef9"; font.pixelSize: 18; font.bold: true }
                Text { text: "• Overall Pass Rate: 26 / 26 (100%)\n• Avg Recall@10: 1.00 (120-resume Round 1 benchmark < 500ms)\n• Grounding Verification: 100%\n• Decision Accuracy: 100%\n• Security Block Rate: 100%\n\nAudit Endpoint: GET /api/sessions/{sessionId}/trace"; color: "#6ee7b7"; font.pixelSize: 14 }
                Item { Layout.fillHeight: true }
            }
        }
    }
}
