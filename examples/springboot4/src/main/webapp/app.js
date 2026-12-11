/*
 * Copyright 2009-2025 Roland Huss
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
document.addEventListener("DOMContentLoaded", () => {
    let c = document.getElementById("console")
    function debug(msg) {
        c.appendChild(document.createElement("span")).innerHTML = `${msg}\n`
    }

    const j = new Jolokia("/jolokia")

    function clear() {
        c.innerHTML = ""
    }

    function version() {
        j.version().then(j => {
            debug(JSON.stringify(j))
        })
    }

    function listDomain() {
        j.search(null).then(j => {
            let beans = []
            j.forEach(mbean => {
                beans.push(mbean)
            })
            beans.sort()
            beans.forEach(mbean => {
                debug(` - ${mbean}`)
            })
        })
    }

    function stats() {
        j.getAttribute("jolokia.example:type=Standard", "Statistics").then(j => {
            debug(JSON.stringify(j))
        })
    }

    function statsSpring() {
        j.getAttribute("jolokia.example:type=SpringManagedResource", "Statistics").then(j => {
            debug(JSON.stringify(j))
        })
    }

    function statsJsonMBean() {
        j.getAttribute("jolokia.example:type=JsonMBean", "Statistics").then(j => {
            debug(JSON.stringify(j))
        })
    }

    function setStatsJsonMBean() {
        const data = document.getElementById("statistics-editor").value
        j.setAttribute("jolokia.example:type=JsonMBean", "Statistics", data).then(j => {
            debug(`Value changed from ${JSON.stringify(j)} to ${data}`)
        }).catch(e => {
            debug(`Error: ${e}`)
        })
    }

    function rawData() {
        j.request(
            { type: "read", mbean: "jolokia.example:type=JsonMBean", attribute: "ReallyRawData" },
            { method: "post", resolve: "response", rawResponse: true }
        ).then(async (response) => {
            const blob = await response.blob()
            const url = URL.createObjectURL(blob)
            const link = document.createElement("a")
            link.href = url
            link.download = "structure.der"
            link.textContent = "Fetch DER data using URL.createObjectURL(blob)"
            const wrapper = document.getElementById("for-dynamic-button");
            wrapper.innerHTML = ""
            wrapper.appendChild(link)
            wrapper.classList.add("active")
        })
        j.request(
            { type: "read", mbean: "jolokia.example:type=JsonMBean", attribute: "RawData" },
            { method: "post", rawResponse: true }
        ).then(async (blob) => {
            const bytes = await blob.bytes()
            debug(`Hex bytes from blob.bytes(): ${bytes.toHex()}`)
            debug(`Base64 bytes from blob.bytes(): ${bytes.toBase64()}`)
            const text = await blob.text()
            debug(`Text from blob.text(): ${text}`)
        })
        j.request(
            { type: "read", mbean: "jolokia.example:type=JsonMBean", attribute: "Statistics" },
            { method: "post", rawResponse: true }
        ).then(r => {
            if (Jolokia.isResponseError(r)) {
                debug(`Error when asking for raw response of non-raw data: ${r.error_type}: ${r.error}`)
            }
        }).catch(e => {
            debug(`Error when asking for raw response of non-raw data: ${e}`)
        })
    }

    debug("Jolokia test application started")

    document.getElementById("clear").addEventListener("click", clear)
    document.getElementById("version").addEventListener("click", version)
    document.getElementById("search").addEventListener("click", listDomain)
    document.getElementById("stats").addEventListener("click", stats)
    document.getElementById("stats-spring").addEventListener("click", statsSpring)
    document.getElementById("stats-json").addEventListener("click", statsJsonMBean)
    document.getElementById("set-stats-json").addEventListener("click", setStatsJsonMBean)
    document.getElementById("raw-data").addEventListener("click", rawData)
})
