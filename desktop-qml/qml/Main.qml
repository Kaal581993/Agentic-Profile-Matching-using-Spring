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
    property string statusText: "Connecting to " + backendUrl + "..."
    property string errorText: ""
    property string sessionId: ""
    property string activeTab: "screening"
    property int corpusCount: 0
    property var selectedFileUrls: []
    property var resumeFeed: []
    property var candidates: []
    property var traceFeed: []
    property string rankDeltaText: ""

    Component.onCompleted: {
        refreshResumes()
    }

    function fileNameFromUrl(urlStr) {
        var idx = urlStr.lastIndexOf("/")
        return idx >= 0 ? decodeURIComponent(urlStr.substring(idx + 1)) : urlStr
    }

    function extractErrorMessage(xhr) {
        if (xhr.status === 0) {
            return "Cannot reach backend at " + backendUrl + " (is Spring Boot running on :8080?)"
        }
        try {
            var body = JSON.parse(xhr.responseText)
            if (body && body.detail) return "HTTP " + xhr.status + ": " + body.detail
            if (body && body.message) return "HTTP " + xhr.status + ": " + body.message
            if (body && body.title) return "HTTP " + xhr.status + ": " + body.title
        } catch (e) {}
        return "HTTP " + xhr.status + (xhr.responseText ? ": " + xhr.responseText.slice(0, 200) : "")
    }

    function refreshResumes() {
        var xhr = new XMLHttpRequest()
        xhr.open("GET", backendUrl + "/api/resumes")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            if (xhr.status >= 200 && xhr.status < 300) {
                var list = JSON.parse(xhr.responseText)
                corpusCount = list.length
                var feed = []
                for (var i = 0; i < list.length; i++) {
                    var item = list[i]
                    var skillsStr = (item.skills && item.skills.length > 0) ? item.skills.join(", ") : "no extracted skills"
                    feed.push({
                        name: item.name || item.id,
                        info: (item.totalExperience || 0) + " yrs · " + skillsStr
                    })
                }
                resumeFeed = feed
                errorText = ""
                statusText = "Live Spring API connected · " + corpusCount + " resume(s) indexed"
            } else {
                errorText = extractErrorMessage(xhr)
                statusText = "Error loading resumes (" + (xhr.status || "offline") + ")"
            }
        }
        xhr.send()
    }

    function runScreening(jdText) {
        errorText = ""
        statusText = "Calling " + backendUrl + "/api/sessions..."
        var xhr = new XMLHttpRequest()
        xhr.open("POST", backendUrl + "/api/sessions")
        xhr.setRequestHeader("Content-Type", "application/json")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            if (xhr.status >= 200 && xhr.status < 300) {
                var data = JSON.parse(xhr.responseText)
                sessionId = data.sessionId || ""
                var report = data.report || {}
                var evals = report.evaluations || []
                var mapped = []
                for (var i = 0; i < evals.length; i++) {
                    var ev = evals[i]
                    var quote = ""
                    if (ev.citations && ev.citations.length > 0 && ev.citations[0].quote) {
                        quote = ev.citations[0].quote
                    } else if (ev.strengths && ev.strengths.length > 0) {
                        quote = ev.strengths[0]
                    } else {
                        quote = "No verified quote returned."
                    }
                    mapped.push({
                        id: ev.candidateId || "",
                        name: ev.candidateName || ev.candidateId || "Unknown",
                        decision: ev.recommendation || "NO_HIRE",
                        score: typeof ev.weightedScore === "number" ? ev.weightedScore.toFixed(3) : "0.000",
                        mustHave: typeof ev.mustHaveMatchRatio === "number" ? Math.round(ev.mustHaveMatchRatio * 100) + "%" : "0%",
                        exp: typeof ev.yearsOfExperience === "number" ? ev.yearsOfExperience.toFixed(1) + " yrs" : "0.0 yrs",
                        quote: quote
                    })
                }
                candidates = mapped
                rankDeltaText = report.rankDeltaExplanation || data.reply || ""
                if (typeof report.totalScreened === "number") {
                    corpusCount = report.totalScreened
                }
                errorText = ""
                statusText = "Live API · session " + sessionId + " · " + mapped.length + " shortlisted"
                refreshTraces()
            } else {
                candidates = []
                rankDeltaText = ""
                errorText = extractErrorMessage(xhr)
                statusText = "Screening failed (" + (xhr.status || "offline") + ")"
            }
        }
        xhr.send(JSON.stringify({ jdText: jdText }))
    }

    function refreshTraces() {
        if (!sessionId) {
            traceFeed = []
            return
        }
        var xhr = new XMLHttpRequest()
        xhr.open("GET", backendUrl + "/api/sessions/" + encodeURIComponent(sessionId) + "/trace")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            if (xhr.status >= 200 && xhr.status < 300) {
                traceFeed = JSON.parse(xhr.responseText)
            }
        }
        xhr.send()
    }

    function uploadSelectedResumes() {
        if (selectedFileUrls.length === 0) {
            statusText = "Pick at least one .pdf, .docx, .txt, or .md file first."
            return
        }
        errorText = ""
        statusText = "Uploading " + selectedFileUrls.length + " resume(s)..."
        resumeUploader.uploadFiles(backendUrl, selectedFileUrls)
    }

    function submitTextResume(name, content) {
        if (name.trim().length < 2 || content.trim().length < 20) {
            errorText = "Enter a candidate name (2+ chars) and at least 20 characters of resume text."
            statusText = "Validation error"
            return
        }
        errorText = ""
        statusText = "Sending text resume to " + backendUrl + "/api/resumes/text..."
        var xhr = new XMLHttpRequest()
        xhr.open("POST", backendUrl + "/api/resumes/text")
        xhr.setRequestHeader("Content-Type", "application/json")
        xhr.onreadystatechange = function() {
            if (xhr.readyState !== XMLHttpRequest.DONE) return
            if (xhr.status >= 200 && xhr.status < 300) {
                var report = JSON.parse(xhr.responseText)
                statusText = "Live API: ingested " + report.ingestedCount + ", skipped " + report.skippedDuplicatesCount + ", failed " + report.failedCount
                errorText = ""
                pasteNameField.text = ""
                pasteContentArea.text = ""
                refreshResumes()
            } else {
                errorText = extractErrorMessage(xhr)
                statusText = "Text resume upload failed (" + (xhr.status || "offline") + ")"
            }
        }
        xhr.send(JSON.stringify({ name: name.trim(), content: content.trim() }))
    }

    Connections {
        target: resumeUploader
        function onUploadFinished(success, message) {
            if (success) {
                var report = JSON.parse(message)
                statusText = "Live API: ingested " + report.ingestedCount + ", skipped " + report.skippedDuplicatesCount + ", failed " + report.failedCount
                errorText = ""
                refreshResumes()
            } else {
                errorText = "Upload failed: " + message
                statusText = "Resume upload failed"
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
                onClicked: { activeTab = "traces"; win.refreshTraces() }
            }
            Item { Layout.fillWidth: true }
            Text {
                text: statusText
                color: win.errorText !== "" ? "#fda4af" : "#9fb0cc"
                font.pixelSize: 12
                elide: Text.ElideRight
            }
        }
    }

    ColumnLayout {
        anchors.fill: parent
        anchors.margins: 20
        spacing: 16

        Rectangle {
            visible: win.errorText !== ""
            Layout.fillWidth: true
            implicitHeight: errorLabel.implicitHeight + 20
            radius: 8
            color: "#3c161d"
            border.color: "#f43f5e"
            Text {
                id: errorLabel
                anchors.fill: parent
                anchors.margins: 10
                text: win.errorText
                color: "#fecdd3"
                font.pixelSize: 12
                wrapMode: Text.WordWrap
            }
        }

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
                Text {
                    visible: win.candidates.length === 0
                    anchors.centerIn: parent
                    width: parent.width - 40
                    horizontalAlignment: Text.AlignHCenter
                    wrapMode: Text.WordWrap
                    color: "#9fb0cc"
                    font.pixelSize: 14
                    text: win.errorText !== ""
                          ? "No candidates returned due to the backend error above."
                          : "No screening results yet. Enter a job description and click Run 3-Round Screening."
                }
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
                Text { text: "Pairwise Comparison & Rank Delta"; color: "#e8eef9"; font.pixelSize: 18; font.bold: true }
                Text {
                    Layout.fillWidth: true
                    wrapMode: Text.WordWrap
                    text: win.rankDeltaText !== ""
                          ? win.rankDeltaText
                          : "Run a live 3-round screening session first to inspect pairwise rank explanations and deterministic deltas."
                    color: "#c8d6ef"
                    font.pixelSize: 14
                }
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
                Text { text: "Live Execution Traces (" + win.traceFeed.length + " events)"; color: "#e8eef9"; font.pixelSize: 18; font.bold: true }
                Text {
                    visible: win.traceFeed.length === 0
                    text: "Run a screening session to inspect persisted execution traces from GET /api/sessions/{sessionId}/trace."
                    color: "#9fb0cc"; font.pixelSize: 13
                }
                ListView {
                    Layout.fillWidth: true
                    Layout.fillHeight: true
                    clip: true
                    spacing: 6
                    model: win.traceFeed
                    delegate: Rectangle {
                        width: ListView.view.width
                        implicitHeight: traceCol.implicitHeight + 14
                        radius: 6
                        color: "#0c111b"
                        border.color: modelData.eventType === "ERROR" ? "#f43f5e" : "#28354d"
                        ColumnLayout {
                            id: traceCol
                            anchors.fill: parent
                            anchors.margins: 8
                            spacing: 2
                            RowLayout {
                                Layout.fillWidth: true
                                Text { text: modelData.nodeName + " [" + modelData.eventType + "]"; color: modelData.eventType === "ERROR" ? "#fda4af" : "#6ee7b7"; font.bold: true; font.pixelSize: 12 }
                                Item { Layout.fillWidth: true }
                                Text { text: (modelData.durationMs || 0) + " ms"; color: "#9fb0cc"; font.pixelSize: 11 }
                            }
                            Text {
                                Layout.fillWidth: true
                                wrapMode: Text.WordWrap
                                visible: (modelData.errorMessage || modelData.outputSummary || "") !== ""
                                text: modelData.errorMessage || modelData.outputSummary || ""
                                color: "#c8d6ef"; font.pixelSize: 11
                            }
                        }
                    }
                }
            }
        }
    }
}
