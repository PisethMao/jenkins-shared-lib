@Library("my-shared-libs@master") _
pipeline {
    agent any
    stages {
        stage('Test Functionality') {
            steps {
                script {
                    helloWorld()
                }
            }
        }
    }
}