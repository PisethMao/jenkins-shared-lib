def call(Map config = [:]) {
    // Image configuration
    def image = config.image
    def scannerImage = config.scannerImage ?: 'aquasec/trivy:latest'
    // Vulnerability configuration
    def severity = config.severity ?: 'CRITICAL,HIGH,MEDIUM'
    def failSeverity = config.failSeverity ?: 'CRITICAL,HIGH'
    // Security gate configuration
    def enforceGate = config.get('enforceGate', false)
    // Validate configuration
    if (!image) {
        error 'Docker image is required for Trivy scanning!'
    }
    if (enforceGate &&
        !severity.tokenize(',').containsAll(failSeverity.tokenize(','))) {
        error 'Failure severities must be included in report severities!'
    }
    script {
        echo "Starting Trivy Scan: ${image}"
        sh 'mkdir -p trivy-report'
        writeFile(
            file: 'trivy-report/html.tpl',
            text: libraryResource('trivy/html.tpl')
        )
        writeFile(
            file: 'trivy-report/trivy-report.css',
            text: libraryResource('trivy/trivy-report.css')
        )
        withEnv([
            "SCAN_IMAGE=${image}",
            "TRIVY_SCANNER_IMAGE=${scannerImage}",
            "SCAN_SEVERITY=${severity}",
            "FAIL_SEVERITY=${failSeverity}"
        ]) {
            sh '''
                echo "Generating Trivy JSON report..."
                docker run --rm \
                    -v /var/run/docker.sock:/var/run/docker.sock \
                    -v trivy-cache:/root/.cache/ \
                    -v "$PWD/trivy-report:/reports" \
                    "$TRIVY_SCANNER_IMAGE" image \
                    --scanners vuln \
                    --severity "$SCAN_SEVERITY" \
                    --exit-code 0 \
                    --format json \
                    --output /reports/trivy-report.json \
                    "$SCAN_IMAGE"
            '''
            sh '''
                echo "Displaying Trivy scan results..."
                docker run --rm \
                    -v "$PWD/trivy-report:/reports" \
                    "$TRIVY_SCANNER_IMAGE" convert \
                    --format table \
                    /reports/trivy-report.json
            '''
            sh '''
                echo "Generating Trivy HTML report..."
                docker run --rm \
                    -v "$PWD/trivy-report:/reports" \
                    "$TRIVY_SCANNER_IMAGE" convert \
                    --format template \
                    --template "@/reports/html.tpl" \
                    --output /reports/trivy-report.html \
                    /reports/trivy-report.json
            '''
            archiveArtifacts(
                artifacts: 'trivy-report/trivy-report.*',
                allowEmptyArchive: false,
                fingerprint: true
            )
            publishHTML(
                target: [
                    reportName: 'Trivy Security Report',
                    reportDir: 'trivy-report',
                    reportFiles: 'trivy-report.html',
                    reportTitles: 'Container Vulnerability Report',
                    includes: 'trivy-report.*',
                    keepAll: true,
                    alwaysLinkToLastBuild: true,
                    allowMissing: false
                ]
            )
            if (enforceGate) {
                echo "Checking security gate: ${failSeverity}"
                sh '''
                    docker run --rm \
                        -v "$PWD/trivy-report:/reports" \
                        "$TRIVY_SCANNER_IMAGE" convert \
                        --severity "$FAIL_SEVERITY" \
                        --exit-code 1 \
                        --format table \
                        /reports/trivy-report.json
                '''
                echo 'Trivy Security Gate passed!'
            } else {
                echo 'Trivy Security Gate disabled: report-only mode.'
            }
        }
        echo 'Trivy Scan completed!'
    }
}