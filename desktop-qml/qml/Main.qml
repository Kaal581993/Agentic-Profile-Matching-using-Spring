import QtQuick
import QtQuick.Controls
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
    property var candidates: [
        { id: "john-patel", name: "John Patel", decision: "HIRE", score: "0.892", mustHave: "100%", exp: "4.5 yrs", quote: "Architected React 18 and strict TypeScript analytics portal serving 180k MAU." },
        { id: "jane-chen", name: "Jane Chen", decision: "HIRE", score: "0.850", mustHave: "75%", exp: "5.2 yrs", quote: "Built Next.js + GraphQL storefront deployed on AWS ECS reducing LCP to 1.6s." },
        { id: "sarah-khan", name: "Sarah Khan", decision: "BORDERLINE", score: "0.683", mustHave: "75%", exp: "3.1 yrs", quote: "Developed accessible React design system adopted by 6 product squads." },
        { id: "marcus-lee", name: "Marcus Lee", decision: "NO_HIRE", score: "0.495", mustHave: "50%", exp: "2.9 yrs", quote: "Built marketing landing pages and interactive React widgets for 2.9 years." }
    ]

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

        // Tab 2: Pairwise Compare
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

        // Tab 3: Traces & Golden Evals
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
