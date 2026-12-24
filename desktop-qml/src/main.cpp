#include <QFile>
#include <QFileInfo>
#include <QGuiApplication>
#include <QHttpMultiPart>
#include <QHttpPart>
#include <QNetworkAccessManager>
#include <QNetworkReply>
#include <QNetworkRequest>
#include <QQmlApplicationEngine>
#include <QQmlContext>
#include <QUrl>

class ResumeUploader : public QObject {
    Q_OBJECT
public:
    explicit ResumeUploader(QObject *parent = nullptr) : QObject(parent) {}

    Q_INVOKABLE void uploadFiles(const QString &baseUrl, const QStringList &fileUrls) {
        auto *multiPart = new QHttpMultiPart(QHttpMultiPart::FormDataType);
        int attached = 0;

        for (const QString &rawUrl : fileUrls) {
            const QUrl url(rawUrl);
            const QString localPath = url.isLocalFile() ? url.toLocalFile() : rawUrl;
            auto *file = new QFile(localPath, multiPart);
            if (!file->open(QIODevice::ReadOnly)) {
                delete file;
                continue;
            }
            const QFileInfo info(localPath);
            QHttpPart part;
            part.setHeader(
                QNetworkRequest::ContentDispositionHeader,
                QVariant(QStringLiteral("form-data; name=\"files\"; filename=\"%1\"").arg(info.fileName()))
            );
            part.setBodyDevice(file);
            multiPart->append(part);
            attached++;
        }

        if (attached == 0) {
            delete multiPart;
            emit uploadFinished(false, QStringLiteral("No readable resume files were selected."));
            return;
        }

        QNetworkRequest request(QUrl(baseUrl + QStringLiteral("/api/resumes/upload")));
        QNetworkReply *reply = m_manager.post(request, multiPart);
        multiPart->setParent(reply);

        connect(reply, &QNetworkReply::finished, this, [this, reply]() {
            const int status = reply->attribute(QNetworkRequest::HttpStatusCodeAttribute).toInt();
            const QString body = QString::fromUtf8(reply->readAll());
            if (reply->error() == QNetworkReply::NoError && status >= 200 && status < 300) {
                emit uploadFinished(true, body);
            } else {
                const QString detail = status > 0
                    ? QStringLiteral("HTTP %1: %2").arg(status).arg(body.isEmpty() ? reply->errorString() : body.left(300))
                    : reply->errorString();
                emit uploadFinished(false, detail);
            }
            reply->deleteLater();
        });
    }

signals:
    void uploadFinished(bool success, const QString &message);

private:
    QNetworkAccessManager m_manager;
};

int main(int argc, char *argv[]) {
    QGuiApplication app(argc, argv);
    app.setApplicationName("TalentMatch AI Desktop");
    app.setApplicationVersion("1.3.0");
    app.setOrganizationName("Airtribe");

    ResumeUploader resumeUploader;

    QQmlApplicationEngine engine;
    engine.rootContext()->setContextProperty("resumeUploader", &resumeUploader);
    QObject::connect(
        &engine,
        &QQmlApplicationEngine::objectCreationFailed,
        &app,
        []() { QCoreApplication::exit(-1); },
        Qt::QueuedConnection
    );

    engine.loadFromModule("TalentMatch", "Main");
    return app.exec();
}

#include "main.moc"
