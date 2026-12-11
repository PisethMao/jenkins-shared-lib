def call(Map config = [:]) {
    // Project configuration
    def projectName = config.name ?: env.JOB_NAME
    def scanPath = config.scanPath ?: '.'
    def reportDir = config.reportDir ?: 'dependency-check-report'
    // Jenkins configuration
    def nvdCredentialsId = config.nvdCredentialsId ?: 'nvd-api-key'
    def installation = config.installation ?: 'OWASP-Dependency-Check'
    def nvdValidForHours = config.get('nvdValidForHours', 24)
    // Vulnerability thresholds
    def failOnCritical = config.get('failOnCritical', 1)
    def failOnHigh = config.get('failOnHigh', 1)
    // Security gate configuration
    def enforceGate = config.get('enforceGate', true)
    def stopBuild = config.get('stopBuild', true)
    // Analyzer configuration
    def disableYarnAudit = config.get('disableYarnAudit', false)
    def yarnArgument = disableYarnAudit ? '--disableYarnAudit' : ''
    // Default exclusions
    def scanExcludes = config.get('scanExcludes', [
        '**/.git/**',
        '**/.next/**',
        "**/${reportDir}/**"
    ])
    // Generate exclusion arguments
    def excludeArguments = scanExcludes.collect {
        "--exclude \"${it}\""
    }.join('\n')
    script {
        echo "Starting OWASP Dependency-Check: ${projectName}"
        withEnv(["ODC_REPORT_DIR=${reportDir}"]) {
            sh 'mkdir -p "$ODC_REPORT_DIR"'
        }
        dependencyCheck(
            nvdCredentialsId: nvdCredentialsId,
            odcInstallation: installation,
            stopBuild: true,
            additionalArguments: """
                --project "${projectName}"
                --scan "${scanPath}"
                --out "${reportDir}"
                --format XML
                --format HTML
                --prettyPrint
                --nvdValidForHours ${nvdValidForHours}
                ${yarnArgument}
                ${excludeArguments}
            """
        )
        if (!fileExists("${reportDir}/dependency-check-report.xml")) {
            error 'Dependency-Check XML report was not generated!'
        }
        if (!fileExists("${reportDir}/dependency-check-report.html")) {
            error 'Dependency-Check HTML report was not generated!'
        }
        archiveArtifacts(
            artifacts: "${reportDir}/*",
            allowEmptyArchive: false,
            fingerprint: true
        )
        publishHTML(
            target: [
                reportName: 'OWASP Dependency-Check Report',
                reportDir: reportDir,
                reportFiles: 'dependency-check-report.html',
                reportTitles: 'Dependency Vulnerability Report',
                keepAll: true,
                alwaysLinkToLastBuild: true,
                allowMissing: false
            ]
        )
        if (enforceGate) {
            echo 'Checking OWASP Security Gate...'
            dependencyCheckPublisher(
                pattern: "${reportDir}/dependency-check-report.xml",
                failedTotalCritical: failOnCritical,
                failedTotalHigh: failOnHigh,
                stopBuild: stopBuild
            )
            echo "Current build result: ${currentBuild.currentResult}"
        } else {
            dependencyCheckPublisher(
                pattern: "${reportDir}/dependency-check-report.xml"
            )
            echo 'OWASP Security Gate disabled: report-only mode.'
        }
        echo 'OWASP Dependency-Check completed!'
    }
}