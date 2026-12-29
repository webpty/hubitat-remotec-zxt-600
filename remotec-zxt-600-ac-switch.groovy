/*
 * Remotec ZXT-600 AC Switch, version 1.0.1
 *
 * Turns a Remotec ZXT-600 into a plain on/off switch for an air conditioner.
 * On and Off replay two codes the unit learned from the original remote.
 *
 * Numbers below come from Remotec's installation guide of June 2017:
 *   parameter 25  learn a code into a slot (0 = OFF, 1 = ON/RESUME)
 *   parameter 26  learning status, read only; reading it clears results 1 and 4
 *   parameter 27  code set in use, 2 bytes (0 = the learned codes)
 *   Basic Set 0x00 = OFF, Basic Set 0xFF = RESUME
 *
 * The guide gives parameter 25 as 2 bytes, two public device databases as 1.
 * The unit is asked first, and the other size is tried if learning does not start.
 */

import groovy.transform.Field
import java.util.concurrent.ConcurrentHashMap

@Field static final Integer PARAM_LEARN = 25
@Field static final Integer PARAM_STATUS = 26
@Field static final Integer PARAM_CODE_SET = 27
@Field static final Integer LEARNED_CODES = 0

@Field static final Map<String, Integer> SLOTS = [ON: 1, OFF: 0]

@Field static final Integer STATUS_IDLE = 0
@Field static final Integer STATUS_OK = 1
@Field static final Integer STATUS_BUSY = 2
@Field static final Integer STATUS_FULL = 3
@Field static final Integer STATUS_FAILED = 4

@Field static final Integer ANSWER_SECONDS = 4
@Field static final Integer POLL_SECONDS = 3
@Field static final Integer LEARN_SECONDS = 60
@Field static final Integer MAX_SECONDS = 120

@Field static final List<String> OWN_ATTRIBUTES = ["switch", "learning"]
@Field static final Map<Integer, Integer> CLASS_VERSIONS = [0x20: 1, 0x70: 1, 0x98: 1]

// Kept in memory, so the device page shows no state variables.
@Field static final ConcurrentHashMap<String, Map> SESSIONS = new ConcurrentHashMap<String, Map>()
@Field static final ConcurrentHashMap<String, Integer> LAST_SLOT = new ConcurrentHashMap<String, Integer>()

metadata {
    definition(
        name: "Remotec ZXT-600 AC Switch",
        namespace: "webpty",
        author: "David",
        importUrl: "https://raw.githubusercontent.com/webpty/hubitat-remotec-zxt-600/main/remotec-zxt-600-ac-switch.groovy",
        singleThreaded: true
    ) {
        capability "Switch"

        command "learnOn"
        command "learnOff"

        attribute "learning", "string"
    }

    preferences {
        input name: "debugLogging", type: "bool", title: "Debug messages in Logs", defaultValue: false
    }
}

// ---------- Hub events ----------

void installed() {
    tidyUp()
}

void updated() {
    tidyUp()
    logInfo("debug messages are ${debugLogging ? 'on' : 'off'}")
}

// ---------- On and Off ----------

void on() {
    sendSwitch("on", 0xFF)
}

void off() {
    sendSwitch("off", 0x00)
}

private void sendSwitch(String value, Integer basicValue) {
    tidyUp()
    sendToUnit([zwave.basicV1.basicSet(value: basicValue)])
    logInfo("sent the ${value.toUpperCase()} code")
    sendEvent(name: "switch", value: value, descriptionText: "${device.displayName} was turned ${value}")
}

// ---------- Learning ----------

void learnOn() {
    startLearning("ON")
}

void learnOff() {
    startLearning("OFF")
}

private void startLearning(String what) {
    tidyUp()
    Map current = session()
    if (current) {
        logInfo("already learning ${current.what}, so Learn ${what} was ignored")
        return
    }
    logDebug("unit details: ${unitDetails()}")
    logInfo("Learn ${what} pressed")
    SESSIONS[key()] = [
        what       : what,
        slot       : SLOTS[what],
        phase      : "asking",
        attempt    : 1,
        created    : now(),
        started    : null,
        statusFirst: null,
        size       : null,
        sizesTried : [],
        waiting    : false,
        answered   : false,
        seenBusy   : false
    ]
    showLearning("Learning ${what}, aim the remote")
    askUnit()
}

// Reading the status first clears an old result, so it is not taken for the new one.
private void askUnit() {
    sendToUnit([configGet(PARAM_STATUS), configGet(PARAM_CODE_SET), configGet(PARAM_LEARN)])
    runIn(ANSWER_SECONDS, "askTimedOut")
}

void askTimedOut() {
    Map s = session()
    if (s?.phase != "asking") return
    if (s.statusFirst != null) {
        logDebug("the unit did not give the size of parameter ${PARAM_LEARN}, using the guide's 2 bytes")
        beginLearning(s)
    } else if (s.attempt < 2) {
        s.attempt++
        logDebug("no answer, asking again")
        askUnit()
    } else {
        finishBadly(s, "No answer from the unit", "the unit did not answer. Check that it has power and is in range")
    }
}

private void beginLearning(Map s) {
    unschedule("askTimedOut")
    s.phase = "learning"
    s.started = now()
    if (s.statusFirst == STATUS_BUSY) {
        if (LAST_SLOT[key()] == s.slot) {
            logInfo("the unit is waiting for the ${s.what} code from the last attempt, so it carries on")
            s.seenBusy = true
            runIn(POLL_SECONDS, "pollLearning")
        } else {
            String earlier = SLOTS.find { it.value == LAST_SLOT[key()] }?.key
            if (earlier) {
                finishBadly(s, "Finish Learn ${earlier} first", "the unit is still waiting for the ${earlier} code. Press Learn ${earlier} and finish that first")
            } else {
                finishBadly(s, "${s.what} failed, try again", "the unit is busy with an earlier learning request. Unplug it, plug it back in and try again")
            }
        }
        return
    }
    sendLearnRequest(s, s.size ?: 2)
}

private void sendLearnRequest(Map s, Integer size) {
    s.size = size
    s.sizesTried << size
    s.waiting = false
    LAST_SLOT[key()] = s.slot
    logDebug("starting to learn into slot ${s.slot}, ${size} byte(s)")
    sendToUnit([configSet(PARAM_LEARN, s.slot, size)])
    runIn(POLL_SECONDS, "pollLearning")
}

void pollLearning() {
    Map s = session()
    if (s?.phase != "learning") return
    if (now() - s.started > LEARN_SECONDS * 1000) {
        if (s.answered) {
            finishBadly(s, "${s.what} failed, try again", "no code was received within ${LEARN_SECONDS} seconds")
        } else {
            finishBadly(s, "No answer from the unit", "the unit stopped answering while learning ${s.what}")
        }
        return
    }
    s.waiting = true
    sendToUnit([configGet(PARAM_STATUS)])
    runIn(POLL_SECONDS, "pollLearning")
}

private void handleStatus(Map s, Integer status) {
    if (s.phase == "asking") {
        s.statusFirst = status
        return
    }
    if (s.phase != "learning" || !s.waiting) return
    s.waiting = false
    s.answered = true

    switch (status) {
        case STATUS_OK:
            logInfo("the unit learned the ${s.what} code")
            useLearnedCodes(s)
            break
        case STATUS_BUSY:
            if (!s.seenBusy) logInfo("the unit is ready for the ${s.what} code")
            s.seenBusy = true
            break
        case STATUS_FULL:
            finishBadly(s, "Memory full", "the unit's memory is full")
            break
        case STATUS_FAILED:
            finishBadly(s, "${s.what} failed, try again", "the unit could not read the remote")
            break
        case STATUS_IDLE:
            if (s.seenBusy) {
                finishBadly(s, "${s.what} failed, try again", "the unit stopped learning without giving a result")
            } else if (s.sizesTried.size() < 2) {
                Integer otherSize = (s.size == 2) ? 1 : 2
                logDebug("learning did not start with ${s.size} byte(s), trying ${otherSize}")
                sendLearnRequest(s, otherSize)
            } else {
                finishBadly(s, "${s.what} failed, try again", "the unit did not start learning")
            }
            break
        default:
            logDebug("unexpected learning status ${status}")
    }
}

// The learned codes are only used once parameter 27 is 0.
private void useLearnedCodes(Map s) {
    unschedule("pollLearning")
    s.phase = "selecting"
    s.attempt = 1
    sendCodeSet()
}

private void sendCodeSet() {
    sendToUnit([configSet(PARAM_CODE_SET, LEARNED_CODES, 2), configGet(PARAM_CODE_SET)])
    runIn(ANSWER_SECONDS, "codeSetTimedOut")
}

void codeSetTimedOut() {
    Map s = session()
    if (s?.phase != "selecting") return
    if (s.attempt < 3) {
        s.attempt++
        logDebug("the unit has not confirmed the learned codes, sending again")
        sendCodeSet()
    } else {
        finishBadly(s, "${s.what} failed, try again", "the code was learned, but the unit did not confirm that it uses the learned codes")
    }
}

private void handleCodeSet(Map s, Integer codeSet) {
    if (codeSet != LEARNED_CODES && device.getDataValue("previousLibraryCode") != codeSet.toString()) {
        device.updateDataValue("previousLibraryCode", codeSet.toString())
        logInfo("the unit was using library code ${codeSet}. Keep this number to go back to the original driver")
    }
    if (s?.phase == "selecting" && codeSet == LEARNED_CODES) {
        finish(s, "${s.what} learned OK")
        logInfo("${s.what} learned OK")
    }
}

private void finishBadly(Map s, String result, String reason) {
    finish(s, result)
    log.warn "${device.displayName}: Learn ${s.what} did not work: ${reason}"
}

private void finish(Map s, String result) {
    unschedule("askTimedOut")
    unschedule("pollLearning")
    unschedule("codeSetTimedOut")
    SESSIONS.remove(key())
    showLearning(result)
}

private void showLearning(String text) {
    sendEvent(name: "learning", value: text, descriptionText: "${device.displayName}: ${text}")
}

private Map session() {
    Map s = SESSIONS[key()]
    if (s && now() - s.created > MAX_SECONDS * 1000) {
        SESSIONS.remove(key())
        return null
    }
    return s
}

private String key() {
    return device.id.toString()
}

// ---------- Messages from the unit ----------

void parse(String description) {
    hubitat.zwave.Command cmd = zwave.parse(description, CLASS_VERSIONS)
    if (cmd) {
        zwaveEvent(cmd)
    } else {
        logDebug("not understood: ${description}")
    }
}

void zwaveEvent(hubitat.zwave.commands.securityv1.SecurityMessageEncapsulation cmd) {
    hubitat.zwave.Command inner = cmd.encapsulatedCommand(CLASS_VERSIONS)
    if (inner) zwaveEvent(inner)
}

void zwaveEvent(hubitat.zwave.commands.configurationv1.ConfigurationReport cmd) {
    Integer parameter = cmd.parameterNumber as Integer
    Integer value = cmd.scaledConfigurationValue as Integer
    logDebug("parameter ${parameter} is ${value}, ${cmd.size} byte(s)")
    Map s = session()

    if (parameter == PARAM_STATUS) {
        if (s) handleStatus(s, value)
    } else if (parameter == PARAM_CODE_SET) {
        handleCodeSet(s, value & 0xFFFF)
    } else if (parameter == PARAM_LEARN && s?.phase == "asking") {
        Integer size = cmd.size as Integer
        if (size in [1, 2]) s.size = size
    }

    if (s?.phase == "asking" && s.size != null && s.statusFirst != null) beginLearning(s)
}

void zwaveEvent(hubitat.zwave.Command cmd) {
    logDebug("ignored: ${cmd}")
}

// ---------- Messages to the unit ----------

private hubitat.zwave.Command configGet(Integer parameter) {
    return zwave.configurationV1.configurationGet(parameterNumber: parameter)
}

private hubitat.zwave.Command configSet(Integer parameter, Integer value, Integer size) {
    return zwave.configurationV1.configurationSet(parameterNumber: parameter, size: size, scaledConfigurationValue: value)
}

// zwaveSecureEncap uses the security the unit joined with, or none.
private void sendToUnit(List<hubitat.zwave.Command> commands) {
    logDebug("sending ${commands}")
    List<String> encoded = commands.collect { zwaveSecureEncap(it) }
    sendHubCommand(new hubitat.device.HubMultiAction(delayBetween(encoded, 300), hubitat.device.Protocol.ZWAVE))
}

// ---------- Housekeeping ----------

// Removes what the original driver left on the device page, and its timers.
private void tidyUp() {
    if (session()) return
    List<String> leftovers = device.currentStates?.collect { it.name }?.unique()?.findAll { !(it in OWN_ATTRIBUTES) } ?: []
    if (!leftovers && !state) return
    unschedule()
    leftovers.each { device.deleteCurrentState(it) }
    state.clear()
    logInfo("removed what the previous driver left on the device page")
}

private Map unitDetails() {
    return ["manufacturer", "deviceType", "deviceId", "inClusters", "secureInClusters", "zwaveSecurePairingComplete", "S2"]
        .collectEntries { [(it): device.getDataValue(it)] }
        .findAll { it.value != null }
}

private void logInfo(String message) {
    log.info "${device.displayName}: ${message}"
}

private void logDebug(String message) {
    if (debugLogging) log.debug "${device.displayName}: ${message}"
}
