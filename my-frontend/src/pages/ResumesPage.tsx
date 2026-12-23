import { FilePlus2, FileText, RefreshCw, Trash2, UploadCloud } from 'lucide-react'
import { useEffect, useId, useRef, useState, type DragEvent, type FormEvent } from 'react'
import { useSession } from '../context/SessionContext'

const ACCEPTED_TYPES = '.pdf,.docx,.txt,.md'

const ResumesPage = () => {
  const {
    resumes,
    report,
    lastIngestion,
    liveBackend,
    busy,
    uploadResumeFiles,
    addTextResume,
    refreshResumes,
  } = useSession()

  const fileInputId = useId()
  const nameInputId = useId()
  const contentInputId = useId()
  const fileInputRef = useRef<HTMLInputElement | null>(null)

  const [selectedFiles, setSelectedFiles] = useState<File[]>([])
  const [dragging, setDragging] = useState(false)
  const [uploadError, setUploadError] = useState('')

  const [candidateName, setCandidateName] = useState('')
  const [resumeContent, setResumeContent] = useState('')
  const [textError, setTextError] = useState('')

  useEffect(() => {
    void refreshResumes()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  const queueFiles = (incoming: FileList | null) => {
    if (!incoming || incoming.length === 0) return
    const next = Array.from(incoming)
    setSelectedFiles((prev) => {
      const seen = new Set(prev.map((f) => `${f.name}:${f.size}:${f.lastModified}`))
      const additions = next.filter((f) => !seen.has(`${f.name}:${f.size}:${f.lastModified}`))
      return [...prev, ...additions]
    })
    setUploadError('')
  }

  const handleDrop = (e: DragEvent<HTMLDivElement>) => {
    e.preventDefault()
    setDragging(false)
    queueFiles(e.dataTransfer.files)
  }

  const handleFileUpload = async (e: FormEvent) => {
    e.preventDefault()
    if (selectedFiles.length === 0) {
      setUploadError('Select at least one .pdf, .docx, .txt, or .md resume file.')
      return
    }
    setUploadError('')
    await uploadResumeFiles(selectedFiles)
    setSelectedFiles([])
    if (fileInputRef.current) {
      fileInputRef.current.value = ''
    }
  }

  const handleTextSubmit = async (e: FormEvent) => {
    e.preventDefault()
    if (candidateName.trim().length < 2) {
      setTextError('Enter a candidate or file name (at least 2 characters).')
      return
    }
    if (resumeContent.trim().length < 20) {
      setTextError('Paste at least 20 characters of resume text.')
      return
    }
    setTextError('')
    await addTextResume(candidateName.trim(), resumeContent.trim())
    setCandidateName('')
    setResumeContent('')
  }

  const removeFile = (index: number) => {
    setSelectedFiles((prev) => prev.filter((_, i) => i !== index))
  }

  return (
    <>
      <section className="page-header">
        <div>
          <h1>Resume Corpus Manager</h1>
          <p className="page-subtitle">
            Upload PDF, DOCX, TXT, or Markdown resumes—or paste raw resume text—to index them into
            Lucene BM25 and PostgreSQL <code>pgvector</code> with SHA-256 deduplication and sandbox
            path validation.
          </p>
        </div>
        <button
          type="button"
          className="btn-secondary"
          onClick={() => void refreshResumes()}
          disabled={busy}
        >
          <RefreshCw size={15} aria-hidden="true" />
          <span>Refresh Corpus ({report.totalScreened})</span>
        </button>
      </section>

      {lastIngestion && (
        <div
          className={`delta-banner${lastIngestion.failedCount > 0 ? ' status-warning' : ''}`}
          role="status"
          aria-live="polite"
        >
          <strong>Last Ingestion Report</strong> — Ingested: {lastIngestion.ingestedCount} &middot;
          Skipped Duplicates: {lastIngestion.skippedDuplicatesCount} &middot; Failed:{' '}
          {lastIngestion.failedCount}
          {lastIngestion.failedFiles.length > 0 && (
            <>
              {'\n'}Rejected/Failed files: {lastIngestion.failedFiles.join(', ')}
            </>
          )}
          {!liveBackend && '\n(Demo Mode — changes update local session state; start Spring Boot on :8080 for persistent disk + pgvector indexing.)'}
        </div>
      )}

      <div className="workspace-grid">
        <section className="card" aria-labelledby="upload-files-heading">
          <h2 id="upload-files-heading" className="section-title">
            <FilePlus2 size={18} aria-hidden="true" style={{ verticalAlign: 'text-bottom', marginInlineEnd: '0.4rem' }} />
            Upload Resume Files
          </h2>

          <form onSubmit={handleFileUpload} noValidate>
            <div
              className={`dropzone${dragging ? ' dragging' : ''}`}
              onDragOver={(e) => {
                e.preventDefault()
                setDragging(true)
              }}
              onDragLeave={() => setDragging(false)}
              onDrop={handleDrop}
            >
              <UploadCloud size={28} aria-hidden="true" />
              <p style={{ margin: '0.4rem 0 0.25rem', fontWeight: 600 }}>
                Drag and drop resumes here, or browse files
              </p>
              <p className="hint" style={{ margin: '0 0 0.75rem' }}>
                Supported: .pdf, .docx, .txt, .md (max 10 MB per file, sandboxed path check)
              </p>
              <label htmlFor={fileInputId} className="btn-secondary">
                Choose Files
              </label>
              <input
                ref={fileInputRef}
                id={fileInputId}
                type="file"
                multiple
                accept={ACCEPTED_TYPES}
                className="visually-hidden"
                aria-invalid={Boolean(uploadError)}
                aria-describedby="upload-help"
                onChange={(e) => queueFiles(e.target.files)}
              />
            </div>

            <span id="upload-help" className="hint" style={{ display: 'block', marginBlock: '0.5rem 0.75rem' }}>
              {uploadError || `${selectedFiles.length} file(s) queued for ingestion.`}
            </span>

            {selectedFiles.length > 0 && (
              <ul className="file-chip-list" aria-label="Selected files">
                {selectedFiles.map((file, idx) => (
                  <li key={`${file.name}-${idx}`} className="file-chip">
                    <FileText size={14} aria-hidden="true" />
                    <span>
                      {file.name} ({Math.max(1, Math.round(file.size / 1024))} KB)
                    </span>
                    <button
                      type="button"
                      className="chip-remove"
                      onClick={() => removeFile(idx)}
                      aria-label={`Remove ${file.name}`}
                    >
                      <Trash2 size={14} aria-hidden="true" />
                    </button>
                  </li>
                ))}
              </ul>
            )}

            <button type="submit" className="btn-primary" disabled={busy || selectedFiles.length === 0}>
              <UploadCloud size={16} aria-hidden="true" />
              <span>Upload &amp; Index Resumes</span>
            </button>
          </form>
        </section>

        <section className="card" aria-labelledby="paste-resume-heading">
          <h2 id="paste-resume-heading" className="section-title">
            <FileText size={18} aria-hidden="true" style={{ verticalAlign: 'text-bottom', marginInlineEnd: '0.4rem' }} />
            Paste Resume Text
          </h2>

          <form onSubmit={handleTextSubmit} noValidate>
            <div className="field">
              <label htmlFor={nameInputId}>Candidate / File Name</label>
              <input
                id={nameInputId}
                name="name"
                type="text"
                placeholder="e.g. Priya Sharma"
                value={candidateName}
                onChange={(e) => {
                  setCandidateName(e.target.value)
                  if (textError) setTextError('')
                }}
                required
              />
            </div>

            <div className="field">
              <label htmlFor={contentInputId}>Resume Content</label>
              <textarea
                id={contentInputId}
                name="content"
                rows={7}
                placeholder="Paste experience, skills, projects, and total years (e.g. 5 years React, TypeScript, GraphQL, AWS)..."
                value={resumeContent}
                onChange={(e) => {
                  setResumeContent(e.target.value)
                  if (textError) setTextError('')
                }}
                aria-invalid={Boolean(textError)}
                aria-describedby="paste-help"
                required
              />
              <span id="paste-help" className="hint">
                {textError || 'Saved as a sanitized .txt file and indexed through the same SHA-256 deduplication pipeline.'}
              </span>
            </div>

            <button type="submit" className="btn-primary" disabled={busy}>
              <FilePlus2 size={16} aria-hidden="true" />
              <span>Add Resume to Corpus</span>
            </button>
          </form>
        </section>
      </div>

      <section className="card" aria-labelledby="corpus-table-heading">
        <h2 id="corpus-table-heading" className="section-title">
          Indexed Candidates ({resumes.length} shown &middot; {report.totalScreened} in Round 1 Corpus)
        </h2>

        <div className="table-wrapper">
          <table className="data-table">
            <caption>Resumes available for hybrid BM25 + pgvector screening</caption>
            <thead>
              <tr>
                <th scope="col">Candidate</th>
                <th scope="col">Experience</th>
                <th scope="col">Normalized Skills</th>
                <th scope="col">SHA-256 Hash</th>
                <th scope="col">Indexed At</th>
              </tr>
            </thead>
            <tbody>
              {resumes.length === 0 ? (
                <tr>
                  <td colSpan={5} data-label="Status">
                    No resumes indexed yet. Upload files or paste resume text above to get started.
                  </td>
                </tr>
              ) : (
                resumes.map((r) => (
                  <tr key={r.id}>
                    <th scope="row">{r.name}</th>
                    <td data-label="Experience">{r.totalExperience.toFixed(1)} yrs</td>
                    <td data-label="Skills">
                      <div className="skill-chip-list">
                        {r.skills.length > 0 ? (
                          r.skills.map((skill) => (
                            <span key={skill} className="badge badge-neutral">
                              {skill}
                            </span>
                          ))
                        ) : (
                          <span className="hint">—</span>
                        )}
                      </div>
                    </td>
                    <td data-label="Hash">
                      <code>{r.rawTextHash.slice(0, 10)}</code>
                    </td>
                    <td data-label="Indexed At">{new Date(r.createdAt).toLocaleString()}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>
    </>
  )
}

export default ResumesPage
