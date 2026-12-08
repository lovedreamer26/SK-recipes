package com.sk.app.data.import

import android.content.Context

/**
 * Рендерер страниц Авито.
 *
 * Обычный HTTP-запрос к Авито возвращает отказ («Доступ ограничен»), поэтому
 * объявление читается браузерным движком — как его видит обычный браузер.
 *
 * Десктопный User-Agent Авито встречает проверочной страницей, поэтому
 * используется мобильный.
 */
class AvitoPageRenderer(context: Context) : BrowserPageRenderer(context) {

    override val hintsScript: String = HINTS_SCRIPT

    companion object {
        /**
         * Подсказки объявления Авито.
         *
         * Данные объявления лежат в `window.__initialData__`: там есть
         * название, цена, описание, фотографии, характеристики, город,
         * продавец и дата публикации. Контактные данные продавца не читаются:
         * по требованиям приложение их не собирает.
         */
        private const val HINTS_SCRIPT = "(function(){try{" +
            "var metas={};var ms=document.querySelectorAll('meta');" +
            "for(var i=0;i<ms.length;i++){var m=ms[i];" +
            "var k=m.getAttribute('property')||m.getAttribute('name')||m.getAttribute('itemprop');" +
            "if(k&&m.getAttribute('content')){metas[k.toLowerCase()]=m.getAttribute('content');}}" +
            "var out={};var it=null;" +
            "try{var d=window.__initialData__;" +
            // Данные приходят строкой: JSON разбирается вручную.
            "if(typeof d==='string'){d=JSON.parse(d);}" +
            "if(d&&d.item&&d.item.item){it=d.item.item;}}catch(e){it=null;}" +
            "if(it){try{" +
            "out.title=it.title||'';" +
            "out.description=(it.description||'').slice(0,4000);" +
            "out.priceValue=(it.price&&it.price.value)||'';" +
            "out.priceOld=(it.price&&it.price.value_old)||'';" +
            "out.priceMetric=(it.price&&it.price.metric)||'';" +
            "out.address=it.address||'';" +
            "out.userType=it.userType||'';" +
            "out.time=it.time||0;" +
            "out.id=it.id||0;" +
            "out.cats=[];" +
            "try{if(it.breadcrumbs){for(var b=0;b<it.breadcrumbs.length;b++){" +
            "var bc=it.breadcrumbs[b];" +
            "out.cats.push([(bc&&bc.name)||'',(bc&&bc.url)||'']);}}}catch(e1){}" +
            "out.images=[];" +
            "try{if(it.images){for(var q=0;q<it.images.length;q++){" +
            "var mm=it.images[q];var best='';var bw=0;" +
            "for(var key in mm){var w=parseInt(key,10)||0;" +
            "if(w>bw&&typeof mm[key]==='string'&&mm[key].indexOf('http')===0){bw=w;best=mm[key];}}" +
            "if(best){out.images.push(best);}}}}catch(e2){}" +
            "out.params=[];" +
            "try{var pp=(it.parameters&&it.parameters.flat)||[];" +
            "for(var z=0;z<pp.length&&z<150;z++){" +
            "var pe=pp[z];if(pe&&pe.title){out.params.push([pe.title,pe.description||'']);}}}catch(e3){}" +
            "out.sellerName=(it.seller&&it.seller.name)||'';" +
            "out.sellerProfile=(it.seller&&it.seller.profileType)||'';" +
            "out.sellerScore=(it.seller&&it.seller.rating&&it.seller.rating.score!=null)" +
            "?String(it.seller.rating.score):'';" +
            "out.sellerRatingText=(it.seller&&it.seller.rating&&it.seller.rating.text)||'';" +
            "out.sellerSummary=(it.seller&&it.seller.summary)||'';" +
            "out.delivery=(it.sellerAddressInfo&&it.sellerAddressInfo.isWithDelivery!=null)" +
            "?String(it.sellerAddressInfo.isWithDelivery):'';" +
            "}catch(e4){}}" +
            // textContent дешевле innerText: страница тяжёлая, а текст нужен только для запасных путей.
            "var text=document.body?document.body.textContent:'';" +
            "var title=document.title||'';var h1='';var hs=document.querySelectorAll('h1');" +
            "if(hs.length>0){h1=(hs[0].innerText||'').trim();}" +
            "var images=[];var is=document.querySelectorAll('img');" +
            "for(var r=0;r<is.length&&images.length<30;r++){" +
            "var s=is[r].currentSrc||is[r].src||'';" +
            "if(s&&s.indexOf('http')===0&&s.indexOf('img.avito.st')>=0){images.push(s);}}" +
            "return JSON.stringify({text:text.slice(0,8000),title:title,h1:h1,metas:metas," +
            "avito:out,images:images});" +
            "}catch(e){return JSON.stringify({text:''});}})()"
    }
}
