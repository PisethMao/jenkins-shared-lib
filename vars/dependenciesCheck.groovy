
def call(Map config = [:]) {
    def projectName = config.name ?: env.JOB_NAME

    script {
        sh 'mkdir -p dependency-check-report'

        dependencyCheck(
            nvdCredentialsId: 'nvd-api-key',
            odcInstallation: 'OWASP-Dependency-Check',
            stopBuild: true,
            additionalArguments: """
                --project "${projectName}"
                --scan .
                --out dependency-check-report
                --format XML
                --format HTML
                --prettyPrint
                --disableYarnAudit
                --nvdValidForHours 24
                --exclude ".git/**"
                --exclude ".next/**"
                --exclude "dependency-check-report/**"
            """
        )

        // dependencyCheckPublisher(
        //     pattern: '**/dependency-check-report/dependency-check-report.xml',
        //     failedTotalCritical: 1,
        //     failedTotalHigh: 1,
        //     failedTotalMedium: 1,
        //     stopBuild: true
        // )
        dependencyCheckPublisher(
            pattern: '**/dependency-check-report/dependency-check-report.xml'
        )
    }
}
