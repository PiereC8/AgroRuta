package pe.agroruta.infrastructure.adapter.out.comprobante;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.DigestMethod;
import javax.xml.crypto.dsig.Reference;
import javax.xml.crypto.dsig.SignatureMethod;
import javax.xml.crypto.dsig.SignedInfo;
import javax.xml.crypto.dsig.Transform;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfo;
import javax.xml.crypto.dsig.keyinfo.KeyInfoFactory;
import javax.xml.crypto.dsig.keyinfo.X509Data;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.crypto.dsig.spec.TransformParameterSpec;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.w3c.dom.Node;

/*
 * COMPROBANTES (envío directo a SUNAT). QUÉ ES: firma el XML con el certificado digital del emisor (.pfx/.p12).
 * CÓMO: firma XML «enveloped» (XMLDSig) dentro de ext:ExtensionContent, canonicalización C14N, RSA-SHA1 y SHA-1, que
 * es lo que pide la guía de SUNAT. El DigestValue es el «valor resumen» que se imprime en el PDF.
 * Solo usa lo que trae Java: no hace falta ninguna librería.
 */
final class FirmaXmlSunat {

    record Firmado(String xml, String valorResumen) {
    }

    private final PrivateKey llave;
    private final X509Certificate certificado;

    private FirmaXmlSunat(PrivateKey llave, X509Certificate certificado) {
        this.llave = llave;
        this.certificado = certificado;
    }

    /** Lee el certificado (PKCS#12) y toma la primera llave privada que encuentre. */
    static FirmaXmlSunat desde(byte[] pkcs12, String clave) {
        try {
            KeyStore almacen = KeyStore.getInstance("PKCS12");
            almacen.load(new ByteArrayInputStream(pkcs12), clave.toCharArray());
            for (String alias : Collections.list(almacen.aliases())) {
                if (almacen.isKeyEntry(alias)) {
                    return new FirmaXmlSunat((PrivateKey) almacen.getKey(alias, clave.toCharArray()),
                            (X509Certificate) almacen.getCertificate(alias));
                }
            }
            throw new IllegalStateException("El certificado no tiene una llave privada");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            // No se incluye la clave ni el contenido en el mensaje.
            throw new IllegalStateException("No se pudo abrir el certificado digital: revisa el archivo y su clave", e);
        }
    }

    X509Certificate certificado() {
        return certificado;
    }

    Firmado firmar(String xml) {
        try {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setNamespaceAware(true);
            fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrica.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document documento = fabrica.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            Node destino = documento.getElementsByTagNameNS(
                    "urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2", "ExtensionContent")
                    .item(0);

            XMLSignatureFactory firmas = XMLSignatureFactory.getInstance("DOM");
            Reference referencia = firmas.newReference("", firmas.newDigestMethod(DigestMethod.SHA1, null),
                    List.of(firmas.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null)), null, null);
            SignedInfo info = firmas.newSignedInfo(
                    firmas.newCanonicalizationMethod(CanonicalizationMethod.INCLUSIVE, (C14NMethodParameterSpec) null),
                    firmas.newSignatureMethod(SignatureMethod.RSA_SHA1, null), List.of(referencia));
            KeyInfoFactory llaves = firmas.getKeyInfoFactory();
            X509Data datos = llaves.newX509Data(List.of(certificado.getSubjectX500Principal().getName(), certificado));
            KeyInfo keyInfo = llaves.newKeyInfo(List.of(datos));

            DOMSignContext contexto = new DOMSignContext(llave, destino);
            contexto.setDefaultNamespacePrefix("ds");
            XMLSignature firma = firmas.newXMLSignature(info, keyInfo, null, ComprobanteUbl.ID_FIRMA, null);
            firma.sign(contexto);

            String valorResumen = Base64.getEncoder().encodeToString(referencia.getDigestValue());
            TransformerFactory fabricaSalida = TransformerFactory.newInstance();
            fabricaSalida.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            fabricaSalida.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            var transformador = fabricaSalida.newTransformer();
            transformador.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            StringWriter salida = new StringWriter();
            transformador.transform(new DOMSource(documento), new StreamResult(salida));
            return new Firmado(salida.toString(), valorResumen);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo firmar el comprobante", e);
        }
    }
}
