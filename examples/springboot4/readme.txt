This example shows how to use Jolokia with Spring Boot 4 and Spring Web MVC (using @EnableWebMvc annotation).

There are three registered example MBeans:
 - jolokia.example:type=JsonMBean - registered with org.jolokia.support.jmx.JolokiaMBeanServerUtil.registerMBean()
 - jolokia.example:type=Standard - registered with org.jolokia.support.jmx.JolokiaMBeanServerUtil.registerMBean()
 - jolokia.example:type=SpringManagedResource - registered with @org.springframework.jmx.export.annotation.ManagedResource

JsonMBean contains binary attributes which can be accessed directly:

    $ curl -i http://localhost:8181/jolokia/read/jolokia.example:type=JsonMBean/RawData
    HTTP/1.1 200
    Cache-Control: no-cache
    Date: Fri, 11 Dec 2026 09:10:33 GMT
    Expires: Fri, 11 Dec 2026 08:10:33 GMT
    Content-Type: application/json;charset=utf-8
    Transfer-Encoding: chunked

    {"request":{"mbean":"jolokia.example:type=JsonMBean","attribute":"RawData","type":"read"},"value":[73,39,109,32,114,97,119,44,32,98,117,116,32,114,101,97,100,97,98,108,101,32,100,97,116,97],"status":200,"timestamp":1796980233}

    $ curl -i http://localhost:8181/jolokia/read/jolokia.example:type=JsonMBean/RawData?rawResponse=true
    HTTP/1.1 200
    Access-Control-Expose-Headers: X-jolokia-raw-response-null,X-jolokia-raw-response-invalid
    Cache-Control: no-cache
    Date: Fri, 11 Dec 2026 09:10:43 GMT
    Expires: Fri, 11 Dec 2026 08:10:43 GMT
    X-Content-Type-Options: nosniff
    Content-Disposition: attachment
    Content-Type: application/octet-stream
    Content-Length: 26

    I'm raw, but readable data

    $ curl -s http://localhost:8181/jolokia/read/jolokia.example:type=JsonMBean/ReallyRawData?rawResponse=true | openssl asn1parse -inform der -i
        0:d=0  hl=2 l=  67 cons: SEQUENCE
        2:d=1  hl=2 l=   1 prim:  INTEGER           :2A
        5:d=1  hl=2 l=  62 prim:  UTF8STRING        :I'm an UTF8STRING inside DER sequence together with an INTEGER
