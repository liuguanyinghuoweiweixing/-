// npm install --prefix ./build/v3tools @resvg/resvg-js@2.6.2
// node docs/ui-redesign/export-compose.cjs
const fs = require('node:fs')
const {Resvg} = require('../../build/v3tools/node_modules/@resvg/resvg-js')
const html = fs.readFileSync(__dirname+'/学习辅导-暖白版-v3.html','utf8')
const res = __dirname+'/../../app/src/main/res/'
const between = (a,b) => html.split(a)[1].split(b)[0]
const paths = between('const paths={','};')
for(const [,name,path] of paths.matchAll(/(\w+):'([^']+)'/g)){
  fs.writeFileSync(res+'drawable/v3_'+name+'.xml',
`<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:strokeColor="#000000" android:strokeWidth="1.85"
        android:strokeLineCap="round" android:strokeLineJoin="round"
        android:pathData="${path}" />
</vector>
`)
}
fs.mkdirSync(res+'drawable-nodpi',{recursive:true})
function art(name,svg,width){
  const source = svg.replace('<svg ', '<svg xmlns="http://www.w3.org/2000/svg" ')
    .replaceAll('var(--ink)','#156452').replaceAll('var(--paper)','#ffffff')
  const data = new Resvg(source,{fitTo:{mode:'width',value:width}}).render()
  console.log(name,data.width,data.height)
  fs.writeFileSync(res+'drawable-nodpi/v3_'+name+'.png',data.asPng())
}
art('scene',between('<template id="scene">','</template>'),1500)
art('logo',between("const logo='","';"),208)
art('desk','<svg class="desk-art"'+between('<svg class="desk-art"','</svg>')+'</svg>',822)
const mini = between('const miniArt=kind=>`','</svg>`;')
const [start,choices]=mini.split("${kind==='review'?`")
const [review,english]=choices.split('`:`')
art('calendar',start+review+'</svg>',300)
art('headset',start+english.split('`}')[0]+'</svg>',300)
