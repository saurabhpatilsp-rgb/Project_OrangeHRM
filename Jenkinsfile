pipeline {
    agent any

    options {
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '10'))
        timeout(time: 45, unit: 'MINUTES')
    }

    triggers {
        // Checks Git every 5 minutes and triggers automatically on new pushes.
        // Works on localhost Jenkins where GitHub webhooks cannot reach directly.
        pollSCM('H/5 * * * *')
    }

    environment {
        IMAGE_NAME     = 'orangehrm-playwright-tests:latest'
        CONTAINER_NAME = "orangehrm-tests-${env.BUILD_NUMBER}"
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Build Docker Image') {
            steps {
                script {
                    if (isUnix()) {
                        sh "docker build -t ${env.IMAGE_NAME} ."
                    } else {
                        bat "docker build -t ${env.IMAGE_NAME} ."
                    }
                }
            }
        }

        stage('Run Tests in Docker') {
            steps {
                script {
                    if (isUnix()) {
                        sh """
                            rm -rf reports screenshots target/surefire-reports
                            mkdir -p reports screenshots target/surefire-reports
                            docker run --rm --ipc=host --name "${env.CONTAINER_NAME}" -v "${env.WORKSPACE}/reports:/app/reports" -v "${env.WORKSPACE}/screenshots:/app/screenshots" -v "${env.WORKSPACE}/target/surefire-reports:/app/target/surefire-reports" "${env.IMAGE_NAME}" mvn -B test -Dheadless=true
                        """
                    } else {
                        bat """
                            if exist reports rmdir /s /q reports
                            if exist screenshots rmdir /s /q screenshots
                            if exist target\\surefire-reports rmdir /s /q target\\surefire-reports
                            mkdir reports screenshots target\\surefire-reports
                            docker run --rm --ipc=host --name "${env.CONTAINER_NAME}" -v "%WORKSPACE%\\reports:/app/reports" -v "%WORKSPACE%\\screenshots:/app/screenshots" -v "%WORKSPACE%\\target\\surefire-reports:/app/target/surefire-reports" ${env.IMAGE_NAME} mvn -B test -Dheadless=true
                        """
                    }
                }
            }
        }
    }

    post {
        always {
            // Reads TestNG/Surefire XML reports for Green (Pass) / Red (Fail) & trend charts
            junit allowEmptyResults: true, testResults: 'target/surefire-reports/TEST-*.xml'

            // Saves ExtentReport.html, XML reports, and failure screenshots inside Jenkins
            archiveArtifacts allowEmptyArchive: true, artifacts: 'reports/**, screenshots/**, target/surefire-reports/**'
        }
        aborted {
            script {
                if (isUnix()) {
                    sh "docker rm -f ${env.CONTAINER_NAME} || true"
                } else {
                    bat "docker rm -f ${env.CONTAINER_NAME} 2>nul || exit /b 0"
                }
            }
        }
    }
}
