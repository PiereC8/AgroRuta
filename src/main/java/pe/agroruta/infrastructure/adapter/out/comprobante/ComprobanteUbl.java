package pe.agroruta.infrastructure.adapter.out.comprobante;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import pe.agroruta.domain.model.DatosComprobante;
import pe.agroruta.domain.model.TipoComprobante;

/*
 * COMPROBANTES (envío directo a SUNAT). QUÉ ES: arma el XML UBL 2.1 de una boleta (03) o factura (01), sin firmar.
 * La firma va después dentro de ext:ExtensionContent (ver FirmaXmlSunat).
 * Las ventas son de productos agrícolas en estado natural: exoneradas del IGV (afectación 20, tributo 9997 EXO), como
 * ya se hacía con el proveedor. Si el régimen del emisor exige otra afectación, se cambia aquí.
 */
final class ComprobanteUbl {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    // Catálogo de productos de SUNAT (UNSPSC): alimentos, bebidas y tabaco.
    private static final String CODIGO_PRODUCTO_SUNAT = "50000000";
    static final String ID_FIRMA = "SignatureSP";

    private ComprobanteUbl() {
    }

    static String codigoTipo(TipoComprobante tipo) {
        return tipo == TipoComprobante.FACTURA ? "01" : "03";
    }

    /** Nombre que SUNAT exige para el archivo: RUC-TIPO-SERIE-NUMERO. */
    static String nombreArchivo(String ruc, DatosComprobante datos) {
        return ruc + "-" + codigoTipo(datos.tipo()) + "-" + datos.serie() + "-" + datos.numero();
    }

    static String xml(DatosEmisor emisor, DatosComprobante datos, LocalTime hora) {
        String total = monto(datos.total().monto());
        DatosComprobante.Cliente cliente = datos.cliente();
        // Sin documento (boleta menor a S/ 700): «clientes varios», DNI 00000000, como con el proveedor.
        boolean sinDocumento = "-".equals(cliente.tipoDocumento());
        StringBuilder x = new StringBuilder(4096);
        x.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
                .append("<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"")
                .append(" xmlns:cac=\"urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2\"")
                .append(" xmlns:cbc=\"urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2\"")
                .append(" xmlns:ds=\"http://www.w3.org/2000/09/xmldsig#\"")
                .append(" xmlns:ext=\"urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2\">")
                .append("<ext:UBLExtensions><ext:UBLExtension><ext:ExtensionContent/></ext:UBLExtension>")
                .append("</ext:UBLExtensions>")
                .append("<cbc:UBLVersionID>2.1</cbc:UBLVersionID>")
                .append("<cbc:CustomizationID>2.0</cbc:CustomizationID>")
                .append(e("cbc:ID", datos.serie() + "-" + datos.numero()))
                .append(e("cbc:IssueDate", datos.fechaEmision().toString()))
                .append(e("cbc:IssueTime", hora.format(HORA)))
                .append("<cbc:InvoiceTypeCode listID=\"0101\">").append(codigoTipo(datos.tipo()))
                .append("</cbc:InvoiceTypeCode>")
                .append("<cbc:Note languageLocaleID=\"1000\">").append(texto(MontoEnLetras.soles(datos.total().monto())))
                .append("</cbc:Note>")
                .append("<cbc:DocumentCurrencyCode>PEN</cbc:DocumentCurrencyCode>")
                // Referencia a la firma digital del emisor.
                .append("<cac:Signature>").append(e("cbc:ID", ID_FIRMA))
                .append("<cac:SignatoryParty><cac:PartyIdentification>").append(e("cbc:ID", emisor.ruc()))
                .append("</cac:PartyIdentification><cac:PartyName>").append(e("cbc:Name", emisor.razonSocial()))
                .append("</cac:PartyName></cac:SignatoryParty>")
                .append("<cac:DigitalSignatureAttachment><cac:ExternalReference>")
                .append(e("cbc:URI", "#" + ID_FIRMA))
                .append("</cac:ExternalReference></cac:DigitalSignatureAttachment></cac:Signature>")
                // Emisor.
                .append("<cac:AccountingSupplierParty><cac:Party>")
                .append("<cac:PartyIdentification><cbc:ID schemeID=\"6\">").append(texto(emisor.ruc()))
                .append("</cbc:ID></cac:PartyIdentification>")
                .append("<cac:PartyName>").append(e("cbc:Name", vacioComo(emisor.nombreComercial(),
                        emisor.razonSocial()))).append("</cac:PartyName>")
                .append("<cac:PartyLegalEntity>").append(e("cbc:RegistrationName", emisor.razonSocial()))
                .append("<cac:RegistrationAddress>").append(e("cbc:ID", emisor.ubigeo()))
                .append("<cbc:AddressTypeCode>0000</cbc:AddressTypeCode>")
                .append(e("cbc:CityName", emisor.provincia())).append(e("cbc:CountrySubentity", emisor.departamento()))
                .append(e("cbc:District", emisor.distrito()))
                .append("<cac:AddressLine>").append(e("cbc:Line", emisor.domicilioFiscal())).append("</cac:AddressLine>")
                .append("<cac:Country><cbc:IdentificationCode>PE</cbc:IdentificationCode></cac:Country>")
                .append("</cac:RegistrationAddress></cac:PartyLegalEntity></cac:Party></cac:AccountingSupplierParty>")
                // Cliente.
                .append("<cac:AccountingCustomerParty><cac:Party><cac:PartyIdentification>")
                .append("<cbc:ID schemeID=\"").append(sinDocumento ? "1" : texto(cliente.tipoDocumento())).append("\">")
                .append(sinDocumento ? "00000000" : texto(cliente.numeroDocumento())).append("</cbc:ID>")
                .append("</cac:PartyIdentification><cac:PartyLegalEntity>")
                .append(e("cbc:RegistrationName", cliente.denominacion()))
                .append("</cac:PartyLegalEntity></cac:Party></cac:AccountingCustomerParty>");
        if (datos.tipo() == TipoComprobante.FACTURA) {
            x.append("<cac:PaymentTerms><cbc:ID>FormaPago</cbc:ID><cbc:PaymentMeansID>Contado</cbc:PaymentMeansID>")
                    .append("</cac:PaymentTerms>");
        }
        x.append("<cac:TaxTotal><cbc:TaxAmount currencyID=\"PEN\">0.00</cbc:TaxAmount>")
                .append(subtotalExonerado(total)).append("</cac:TaxTotal>")
                .append("<cac:LegalMonetaryTotal>")
                .append("<cbc:LineExtensionAmount currencyID=\"PEN\">").append(total).append("</cbc:LineExtensionAmount>")
                .append("<cbc:TaxInclusiveAmount currencyID=\"PEN\">").append(total).append("</cbc:TaxInclusiveAmount>")
                .append("<cbc:PayableAmount currencyID=\"PEN\">").append(total).append("</cbc:PayableAmount>")
                .append("</cac:LegalMonetaryTotal>");
        int linea = 1;
        for (DatosComprobante.Item item : datos.items()) {
            String valorLinea = monto(item.total().monto());
            String unitario = monto(item.valorUnitario().monto());
            x.append("<cac:InvoiceLine>").append(e("cbc:ID", String.valueOf(linea++)))
                    .append("<cbc:InvoicedQuantity unitCode=\"").append(texto(item.unidadMedida())).append("\">")
                    .append(item.cantidad().stripTrailingZeros().toPlainString()).append("</cbc:InvoicedQuantity>")
                    .append("<cbc:LineExtensionAmount currencyID=\"PEN\">").append(valorLinea)
                    .append("</cbc:LineExtensionAmount>")
                    // Precio unitario con impuestos (aquí igual al valor: no lleva IGV).
                    .append("<cac:PricingReference><cac:AlternativeConditionPrice>")
                    .append("<cbc:PriceAmount currencyID=\"PEN\">").append(unitario).append("</cbc:PriceAmount>")
                    .append("<cbc:PriceTypeCode>01</cbc:PriceTypeCode>")
                    .append("</cac:AlternativeConditionPrice></cac:PricingReference>")
                    .append("<cac:TaxTotal><cbc:TaxAmount currencyID=\"PEN\">0.00</cbc:TaxAmount>")
                    .append(subtotalExonerado(valorLinea)).append("</cac:TaxTotal>")
                    .append("<cac:Item>").append(e("cbc:Description", item.descripcion()))
                    .append("<cac:SellersItemIdentification>").append(e("cbc:ID", item.codigo()))
                    .append("</cac:SellersItemIdentification>")
                    .append("<cac:CommodityClassification><cbc:ItemClassificationCode>").append(CODIGO_PRODUCTO_SUNAT)
                    .append("</cbc:ItemClassificationCode></cac:CommodityClassification></cac:Item>")
                    .append("<cac:Price><cbc:PriceAmount currencyID=\"PEN\">").append(unitario)
                    .append("</cbc:PriceAmount></cac:Price></cac:InvoiceLine>");
        }
        return x.append("</Invoice>").toString();
    }

    private static String subtotalExonerado(String base) {
        return "<cac:TaxSubtotal><cbc:TaxableAmount currencyID=\"PEN\">" + base + "</cbc:TaxableAmount>"
                + "<cbc:TaxAmount currencyID=\"PEN\">0.00</cbc:TaxAmount><cac:TaxCategory>"
                + "<cbc:Percent>0</cbc:Percent><cbc:TaxExemptionReasonCode>20</cbc:TaxExemptionReasonCode>"
                + "<cac:TaxScheme><cbc:ID>9997</cbc:ID><cbc:Name>EXO</cbc:Name><cbc:TaxTypeCode>VAT</cbc:TaxTypeCode>"
                + "</cac:TaxScheme></cac:TaxCategory></cac:TaxSubtotal>";
    }

    private static String e(String etiqueta, String valor) {
        return "<" + etiqueta + ">" + texto(valor) + "</" + etiqueta + ">";
    }

    private static String monto(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String vacioComo(String valor, String otro) {
        return valor == null || valor.isBlank() ? otro : valor;
    }

    /** Escapa lo que tiene significado en XML (un nombre como «A & B» no rompe el documento). */
    static String texto(String valor) {
        if (valor == null) {
            return "";
        }
        return valor.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
