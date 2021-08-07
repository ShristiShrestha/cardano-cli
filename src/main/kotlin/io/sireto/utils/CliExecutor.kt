package io.sireto.utils

import io.sireto.components.LogProperties
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.EnableConfigurationProperties
import java.io.File
import java.io.IOException
import java.util.*
import java.util.concurrent.TimeUnit
import java.util.stream.Collectors


/**
 * Meta-Inf:
 * @author bipin [bipin@sireto.io]
 * @project artano
 * @company Sireto Technology [info@sireto.io]
 **/

class CliExecutor(private val logProperties: LogProperties) {
    private val logger = LoggerFactory.getLogger(CliExecutor::class.java)

    /**
     * Object retuened after command line execution
     */
    data class CliResponse(val exitCode: Int = 1, val output: String? = null, val error: String? = null, val success: Boolean = exitCode == 0 && error.isNullOrBlank())



        /**
         * @deprecated Use @link{#runCliCommand()} instead
         */
        @Deprecated("String splitting is done by space character and might result in wild behaviours")
        fun runAsCliCommand(command: String, workingDir: File, env: Map<String, String>? = null, disableErrorLog: Boolean = false): CliResponse {
            val parts = "\\s".toRegex().split(command)
            return runCliCommand(parts.toTypedArray(), workingDir, env, disableErrorLog);
        }

        /**
         * run a string as a CLI command
         * @param commandParams contains the command as first item and may contain arguments to the program in rest of the items.
         * @param workingDir working directory where the command is to execute
         * @param env environment variables to be set in the process before executing the command
         * @param disableErrorLog if log should be avoided (forced) in case of any errors.
         * @return response object
         */
        fun runCliCommand(commandParams: Array<String>, workingDir: File, env: Map<String, String>? = null, disableErrorLog: Boolean = false): CliResponse {
            val response = try {

                // convert command to parts

                // make a process builder
                val procBuilder = ProcessBuilder(*commandParams)
                    .directory(workingDir)
                    .redirectOutput(ProcessBuilder.Redirect.PIPE)
                    .redirectError(ProcessBuilder.Redirect.PIPE)

                // if envrionment variables are available, set it to the process builder
                env?.run {
                    val procEnv = procBuilder.environment()
                    for (m in env) {
                        procEnv[m.key] = m.value
                    }
                }

                // start the process
                val proc = procBuilder.start()

                // wait for the process to run and read the output
                proc.waitFor(30, TimeUnit.SECONDS)
                var code: Int
                if (proc.isAlive) {
                    logger.error("Command took too long :")
                    proc.destroyForcibly()
                    code = 255
                } else {
                    code = proc.exitValue()
                }
                val response = proc.inputStream.bufferedReader().readText()
                val error = proc.errorStream.bufferedReader().readText()
                CliResponse(code, output = response, error = error)


            } catch (e: IOException) {
                e.printStackTrace()
                CliResponse(1, error = e.message)
            }

            log(
                commandParams.joinToString(" ") { v -> if (v.contains(' ')) "\"$v\"" else v },
                response, workingDir.absolutePath, disableErrorLog, false
            )
            return response
        }

        /**
         * Run a string command as a script. it will first write the command in a script file, execute the script and
         * remove the temporary script.
         * @param workingDir working directory where the command is to execut
         * @param envVars environment variables to be set in the process before executing the command
         * @return response object
         */
        @Deprecated("This vodoo should be unnessary if string is not run as script")
        fun runAsScript(command: String, workingDir: File, envVars: Map<String, String> = mapOf()): CliResponse {
            // make any dirs for script
            File("$workingDir/temporary-scripts").mkdirs()
            // create script file
            val script = File("$workingDir/temporary-scripts/${Date().time}.sh")
            // parse all env vars to a string for defining it on top of script file
            val exportEnv: String = envVars.keys.stream().map { "export $it='${envVars.get(it)}'" }.collect(Collectors.joining("\n"))
            val response = try {
                // write script content
                script.writeText(" #!/bin/sh\n$exportEnv\n$this")
                // execute script
                val exec = Runtime.getRuntime().exec("sh -e ${script.absolutePath}")
                exec.waitFor(30, TimeUnit.SECONDS)
                if (exec.isAlive) {
                    logger.warn("CLI command took more than 30 seconds, killin it!")
                    exec.destroyForcibly()
                }
                // parse response from output stream
                val response = exec.inputStream.bufferedReader().readText()
                // parse error from error stream
                val error = exec.errorStream.bufferedReader().readText()
                // form the response object and return
                if (logProperties.logCardanoCliResponse) logger.info("[CLI $workingDir]<< \n${response} ")
                CliResponse(exec.exitValue(), output = response, error = error)
            } finally {
                // in case of any failure, remove the temporary script file anyway
                if (logProperties.deleteTemporaryScriptFiles) script.delete()
            }
            // log and return
            log(command, response, workingDir.absolutePath, false, true)
            return response
        }


        /**
         * A method used to define all log statements for CLI commands / responses / errors at one place
         * @param command executed command
         * @param response response obtained
         * @param workingDir directory where command was executed
         * @param forceDisable if true, it will log nothing
         * @param isScript if the command was executed as a script file
         */
        private fun log(command: String, response: CliResponse, workingDir: String, forceDisable: Boolean, isScript: Boolean) {
            if (!response.error.isNullOrBlank() && forceDisable) return
            val showLog = (logProperties.logCardanoCliOutputOnErrorOnly && !response.success)
            // print the command executed
            if (logProperties.logCardanoCliCommand || showLog)
                logger.info("[CLI${if (isScript) " Script" else ""} $workingDir]>> \n$command")
            // print the resposne
            if (logProperties.logCardanoCliResponse || showLog)
                logger.info("[CLI $workingDir]<<"
                        + (if (!response.output.isNullOrBlank()) "\n${response.output}" else "")
                        + (if (!response.error.isNullOrBlank()) "\n<EX> ${response.error}" else ""))
            // print the details of the txn file
            if (showLog) {
                command.split(" ").stream().filter { it.trim().endsWith(".txn") }.forEach {
                    val part = it.trim()
                    if (part.endsWith(".txn")) {
                        val file = File(part)
                        if (file.exists()) {
                            logger.info("[DEBUG cat $part]\n${file.readText()}")
                        }
                    }
                }
            }
        }
}